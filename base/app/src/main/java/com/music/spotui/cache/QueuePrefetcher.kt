package com.music.spotui.cache

import com.music.spotui.data.preferences.PrefetchMode
import com.music.spotui.di.LocalRepeat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext

/** One upcoming extension track eligible for background lookahead. */
data class PrefetchCandidate(
    val trackId: String,
    val uri: String,
    val estimatedWaitMs: Long = 0L,
)

/** Extension stream details needed to decide whether and how long to warm a track. */
data class ResolvedPrefetchStream(
    val url: String,
    val headers: Map<String, String>,
    val manifest: String?,
    val keepMs: Long,
    val expiresInMs: Long?,
    val hasTransform: Boolean = false,
    val allowedByPolicy: Boolean = true,
)

/** Live runtime policy snapshot evaluated before starting and between each lookahead step. */
data class PrefetchPolicy(
    val mode: PrefetchMode,
    val depth: Int,
    val metered: Boolean,
    val dataSaverActive: Boolean,
    val online: Boolean,
    val casting: Boolean,
    val energySaver: Boolean = false,
    val bodyCacheCapBytes: Long = DEFAULT_UNMETERED_BODY_CAP_BYTES,
    val sourcesAvailable: (trackId: String) -> Boolean = { true },
) {
    fun permitsRun(): Boolean =
        online && !casting && !dataSaverActive && mode.allows(metered)

    companion object {
        const val DEFAULT_UNMETERED_BODY_CAP_BYTES = 128L * 1024L * 1024L
    }
}

/**
 * Multi-track lookahead prefetcher for extension-backed queues.
 *
 * Uses a short adaptive startup delay ([STEADY_DELAY_MS] during normal playback, raised to
 * [RAPID_SKIP_DELAY_MS] while skipping quickly through tracks), respects URL expiration
 * (`keepMs`/`expiresInMs`), source cooldowns, `LosslessWifiPref`, `DataSaver`, metered
 * policies, [ThermalGuard], and [BackgroundBudget].
 *
 * For the immediate next track, warms its start (DASH first segment or [StreamHead]) and
 * caches the audio body into `ExtStreamCache` so track boundaries play gaplessly and survive
 * transient drops. For deeper queue tracks (+2..+3), resolves URLs and warms their start
 * bytes when the URL lifetime covers the estimated wait until playback.
 */
class QueuePrefetcher(
    private val scope: CoroutineScope,
    private val thermalGuard: ThermalGuard,
    private val budget: BackgroundBudget,
    private val policyProvider: () -> PrefetchPolicy,
    private val resolveStream: suspend (PrefetchCandidate) -> ResolvedPrefetchStream?,
    private val warmDash: suspend (PrefetchCandidate, ResolvedPrefetchStream) -> Long,
    private val warmHead: suspend (
        candidate: PrefetchCandidate,
        stream: ResolvedPrefetchStream,
        untilMs: Long,
        keepGoing: () -> Boolean,
    ) -> Long,
    private val cacheBody: suspend (
        candidate: PrefetchCandidate,
        maxBytes: Long,
        keepGoing: () -> Boolean,
    ) -> Long,
    private val onNetworkLoad: () -> Unit = {},
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val delayFn: suspend (Long) -> Unit = { ms -> delay(ms) },
) {
    private val lock = Any()
    private var job: Job? = null
    private var activeKeys: List<String> = emptyList()
    private var lastScheduleMs: Long = 0L
    private var rapidSkipStreak: Int = 0

    /**
     * Schedules lookahead prefetching for [candidates] (ordered from immediate next onward).
     * Re-scheduling with an identical active target list leaves the running job undisturbed;
     * any change cancels the previous job immediately.
     */
    fun schedule(candidates: List<PrefetchCandidate>, forceRestart: Boolean = false) {
        val policy = policyProvider()
        val effectiveDepth = effectiveDepth(policy)
        if (effectiveDepth <= 0) {
            cancel()
            return
        }

        val unique = ArrayList<PrefetchCandidate>(effectiveDepth)
        val seen = HashSet<String>(effectiveDepth * 2)
        for (c in candidates) {
            if (c.trackId.isBlank() || !seen.add(c.trackId)) continue
            unique.add(c)
            if (unique.size >= effectiveDepth) break
        }
        if (unique.isEmpty()) {
            cancel()
            return
        }

        val targetKeys = unique.map { it.trackId }
        val startDelayMs: Long
        synchronized(lock) {
            if (!forceRestart && job?.isActive == true && activeKeys == targetKeys) {
                return
            }
            job?.cancel()
            val now = clockMs()
            val rapid = lastScheduleMs != 0L && (now - lastScheduleMs) < RAPID_SKIP_WINDOW_MS
            rapidSkipStreak = if (rapid) (rapidSkipStreak + 1).coerceAtMost(MAX_RAPID_STREAK) else 0
            lastScheduleMs = now
            startDelayMs = if (rapidSkipStreak > 0) RAPID_SKIP_DELAY_MS else STEADY_DELAY_MS
            activeKeys = targetKeys
            val launched = scope.launch {
                try {
                    runPlan(unique, startDelayMs)
                } finally {
                    synchronized(lock) {
                        if (activeKeys == targetKeys && job?.isActive != true) {
                            activeKeys = emptyList()
                        }
                    }
                }
            }
            job = launched
        }
    }

    /** Cancels any in-flight prefetch and clears the active target snapshot. */
    fun cancel() {
        synchronized(lock) {
            job?.cancel()
            job = null
            activeKeys = emptyList()
        }
    }

    /** Cancels in-flight work and resets the rapid-skip detector (e.g. on stop or source change). */
    fun reset() {
        synchronized(lock) {
            job?.cancel()
            job = null
            activeKeys = emptyList()
            lastScheduleMs = 0L
            rapidSkipStreak = 0
        }
    }

    private suspend fun runPlan(candidates: List<PrefetchCandidate>, startDelayMs: Long) {
        val activeJob = coroutineContext[Job]
        fun stillRunning(): Boolean = activeJob?.isActive != false
        if (startDelayMs > 0L) delayFn(startDelayMs)
        val initialPolicy = policyProvider()
        val initialDepth = effectiveDepth(initialPolicy)
        if (initialDepth <= 0) return

        val limit = minOf(candidates.size, initialDepth)
        for (idx in 0 until limit) {
            val candidate = candidates[idx]
            val policy = policyProvider()
            val liveDepth = effectiveDepth(policy)
            if (idx >= liveDepth) return
            if (!policy.sourcesAvailable(candidate.trackId)) continue

            onNetworkLoad()
            val stream = try {
                resolveStream(candidate)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } ?: continue

            if (!stream.allowedByPolicy) continue
            if (stream.keepMs < MIN_USEFUL_KEEP_MS) continue

            // Skip warming bytes for deeper tracks when the signed URL will expire before playback reaches them.
            val expiresTooSoon = idx > 0 &&
                stream.expiresInMs != null &&
                stream.expiresInMs > 0L &&
                candidate.estimatedWaitMs > 0L &&
                stream.expiresInMs <= candidate.estimatedWaitMs + EXPIRY_MARGIN_MS
            if (expiresTooSoon) continue

            val postResolve = policyProvider()
            if (effectiveDepth(postResolve) <= idx) return

            val metered = postResolve.metered
            if (budget.canSpend(HEAD_ESTIMATE_BYTES, metered)) {
                val warmedBytes = try {
                    if (stream.manifest != null) {
                        warmDash(candidate, stream)
                    } else if (!stream.hasTransform && stream.url.isNotBlank()) {
                        val untilMs = clockMs() + stream.keepMs
                        warmHead(candidate, stream, untilMs) {
                            stillRunning() && canContinueAt(idx)
                        }
                    } else {
                        0L
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    0L
                }
                if (warmedBytes > 0L) budget.record(warmedBytes, metered)
            }

            if (idx == 0) {
                val bodyPolicy = policyProvider()
                if (!canCacheBody(bodyPolicy)) continue
                val bodyMetered = bodyPolicy.metered
                val remainingBudget = budget.remaining(bodyMetered)
                val cap = if (bodyMetered) {
                    minOf(METERED_BODY_CAP_BYTES, bodyPolicy.bodyCacheCapBytes, remainingBudget)
                } else {
                    minOf(bodyPolicy.bodyCacheCapBytes, remainingBudget)
                }
                if (cap < MIN_BODY_CACHE_BYTES) continue
                val cachedBytes = try {
                    cacheBody(candidate, cap) {
                        stillRunning() && canCacheBody(policyProvider())
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    0L
                }
                if (cachedBytes > 0L) budget.record(cachedBytes, bodyMetered)
            }
        }
    }

    private fun canContinueAt(index: Int): Boolean {
        val policy = policyProvider()
        return effectiveDepth(policy) > index
    }

    private fun canCacheBody(policy: PrefetchPolicy): Boolean {
        if (!policy.permitsRun()) return false
        if (policy.energySaver) return false
        return thermalGuard.level() == ThermalGuard.Level.FULL
    }

    private fun effectiveDepth(policy: PrefetchPolicy): Int {
        if (!policy.permitsRun()) return 0
        val thermal = thermalGuard.level()
        if (thermal == ThermalGuard.Level.PAUSED) return 0
        val requested = PrefetchMode.clampDepth(policy.depth)
        return when {
            thermal == ThermalGuard.Level.REDUCED -> 1
            policy.energySaver -> 1
            else -> requested
        }
    }

    companion object {
        const val STEADY_DELAY_MS = 3_500L
        const val RAPID_SKIP_WINDOW_MS = 2_500L
        const val RAPID_SKIP_DELAY_MS = 6_000L
        const val MIN_USEFUL_KEEP_MS = 15_000L
        const val EXPIRY_MARGIN_MS = 15_000L
        const val HEAD_ESTIMATE_BYTES = 512L * 1024L
        const val MIN_BODY_CACHE_BYTES = 512L * 1024L
        const val METERED_BODY_CAP_BYTES = 4L * 1024L * 1024L
        private const val MAX_RAPID_STREAK = 8

        /**
         * Collects up to [depth] upcoming extension tracks from [queue] after [currentIndex],
         * honoring repeat modes, skipping hidden tracks and non-extension local/downloaded items,
         * and accumulating [PrefetchCandidate.estimatedWaitMs].
         */
        fun <T> selectUpcoming(
            queue: List<T>,
            currentIndex: Int,
            depth: Int,
            repeatMode: Int,
            remainingCurrentMs: Long,
            isHidden: (T) -> Boolean,
            toCandidate: (track: T, waitMs: Long) -> PrefetchCandidate?,
            durationMs: (T) -> Long,
        ): List<PrefetchCandidate> {
            val wanted = depth.coerceIn(0, PrefetchMode.MAX_DEPTH)
            if (wanted == 0 || queue.isEmpty() || currentIndex !in queue.indices) return emptyList()
            if (repeatMode == LocalRepeat.ONE) return emptyList()

            val wrap = repeatMode == LocalRepeat.ALL && queue.size > 1
            val maxSteps = queue.size - 1
            val out = ArrayList<PrefetchCandidate>(wanted)
            val seen = HashSet<String>(wanted * 2)
            var waitMs = remainingCurrentMs.coerceAtLeast(0L)
            var idx = currentIndex

            for (step in 1..maxSteps) {
                val nextIdx = idx + 1
                idx = when {
                    nextIdx < queue.size -> nextIdx
                    wrap -> 0
                    else -> break
                }
                if (idx == currentIndex) break
                val item = queue[idx]
                if (isHidden(item)) continue
                val candidate = toCandidate(item, waitMs)
                if (candidate != null && candidate.trackId.isNotBlank() && seen.add(candidate.trackId)) {
                    out.add(candidate)
                    if (out.size >= wanted) break
                }
                waitMs += durationMs(item).coerceAtLeast(0L)
            }
            return out
        }
    }
}
