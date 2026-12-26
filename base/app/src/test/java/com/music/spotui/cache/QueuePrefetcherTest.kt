package com.music.spotui.cache

import android.os.PowerManager
import com.music.spotui.data.preferences.PrefetchMode
import com.music.spotui.di.LocalRepeat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QueuePrefetcherTest {

    private fun candidate(id: String, waitMs: Long = 0L) =
        PrefetchCandidate(trackId = id, uri = "myspoti-ext://track/$id", estimatedWaitMs = waitMs)

    private fun stream(
        id: String,
        manifest: String? = null,
        keepMs: Long = 600_000L,
        expiresInMs: Long? = null,
        allowed: Boolean = true,
    ) = ResolvedPrefetchStream(
        url = if (manifest == null) "https://cdn.example.com/$id.flac" else "",
        headers = emptyMap(),
        manifest = manifest,
        keepMs = keepMs,
        expiresInMs = expiresInMs,
        allowedByPolicy = allowed,
    )

    private fun defaultPolicy(
        mode: PrefetchMode = PrefetchMode.WIFI_ONLY,
        depth: Int = 3,
        metered: Boolean = false,
        dataSaverActive: Boolean = false,
        online: Boolean = true,
        casting: Boolean = false,
        energySaver: Boolean = false,
        bodyCap: Long = 64L * 1024L * 1024L,
        sourcesAvailable: (String) -> Boolean = { true },
    ) = PrefetchPolicy(
        mode = mode,
        depth = depth,
        metered = metered,
        dataSaverActive = dataSaverActive,
        online = online,
        casting = casting,
        energySaver = energySaver,
        bodyCacheCapBytes = bodyCap,
        sourcesAvailable = sourcesAvailable,
    )

    private class Harness(
        scope: TestScope,
        var thermalStatus: Int = PowerManager.THERMAL_STATUS_NONE,
        var nowMs: Long = 10_000L,
        val budget: BackgroundBudget = BackgroundBudget(clockMs = { 10_000L }),
        var policy: PrefetchPolicy = PrefetchPolicy(
            mode = PrefetchMode.WIFI_ONLY,
            depth = 3,
            metered = false,
            dataSaverActive = false,
            online = true,
            casting = false,
        ),
        var resolver: suspend (PrefetchCandidate) -> ResolvedPrefetchStream? = { c ->
            ResolvedPrefetchStream(
                url = "https://cdn.example.com/${c.trackId}.flac",
                headers = emptyMap(),
                manifest = null,
                keepMs = 600_000L,
                expiresInMs = null,
            )
        },
        var dashBytes: Long = 256L * 1024L,
        var headBytes: Long = 512L * 1024L,
        var bodyBytes: Long = 2L * 1024L * 1024L,
    ) {
        val delays = mutableListOf<Long>()
        val resolved = mutableListOf<String>()
        val warmedDash = mutableListOf<String>()
        val warmedHead = mutableListOf<Pair<String, Long>>()
        val cachedBodies = mutableListOf<Pair<String, Long>>()

        val prefetcher = QueuePrefetcher(
            scope = scope,
            thermalGuard = ThermalGuard { thermalStatus },
            budget = budget,
            policyProvider = { policy },
            resolveStream = { c ->
                resolved += c.trackId
                resolver(c)
            },
            warmDash = { c, _ ->
                warmedDash += c.trackId
                dashBytes
            },
            warmHead = { c, _, untilMs, _ ->
                warmedHead += c.trackId to untilMs
                headBytes
            },
            cacheBody = { c, maxBytes, _ ->
                cachedBodies += c.trackId to maxBytes
                minOf(bodyBytes, maxBytes)
            },
            clockMs = { nowMs },
            delayFn = { ms ->
                delays += ms
                kotlinx.coroutines.delay(ms)
            },
        )
    }

    @Test
    fun prefetchesUpToDepthWithBodyForImmediateNextAndHeadsForRest() = runTest {
        val h = Harness(this, policy = defaultPolicy(depth = 3))
        h.prefetcher.schedule(listOf(candidate("t1"), candidate("t2"), candidate("t3"), candidate("t4")))

        advanceTimeBy(QueuePrefetcher.STEADY_DELAY_MS - 1L)
        runCurrent()
        assertTrue("must not resolve before steady delay", h.resolved.isEmpty())

        advanceUntilIdle()
        assertEquals(listOf(QueuePrefetcher.STEADY_DELAY_MS), h.delays)
        assertEquals(listOf("t1", "t2", "t3"), h.resolved)
        assertEquals(listOf("t1", "t2", "t3"), h.warmedHead.map { it.first })
        assertEquals(listOf("t1"), h.cachedBodies.map { it.first })
    }

    @Test
    fun rapidSkipsCancelPreviousAndBackOffDelay() = runTest {
        val h = Harness(this, policy = defaultPolicy(depth = 2))
        h.prefetcher.schedule(listOf(candidate("a1"), candidate("a2")))
        advanceTimeBy(1_000L)
        runCurrent()
        assertTrue(h.resolved.isEmpty())

        h.nowMs += 1_000L
        h.prefetcher.schedule(listOf(candidate("b1"), candidate("b2")))
        advanceTimeBy(QueuePrefetcher.STEADY_DELAY_MS)
        runCurrent()
        assertTrue("rapid skip must wait longer debounce before asking sources", h.resolved.isEmpty())

        advanceUntilIdle()
        assertEquals(listOf(QueuePrefetcher.STEADY_DELAY_MS, QueuePrefetcher.RAPID_SKIP_DELAY_MS), h.delays)
        assertEquals(listOf("b1", "b2"), h.resolved)
    }

    @Test
    fun identicalTargetListDoesNotRestartOrTriggerRapidSkip() = runTest {
        val gate = CompletableDeferred<Unit>()
        val h = Harness(
            this,
            policy = defaultPolicy(depth = 2),
            resolver = { c ->
                gate.await()
                stream(c.trackId)
            },
        )
        val targets = listOf(candidate("t1"), candidate("t2"))
        h.prefetcher.schedule(targets)
        advanceTimeBy(QueuePrefetcher.STEADY_DELAY_MS)
        runCurrent()

        h.nowMs += 500L
        h.prefetcher.schedule(targets)
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(QueuePrefetcher.STEADY_DELAY_MS), h.delays)
        assertEquals(listOf("t1", "t2"), h.resolved)
    }

    @Test
    fun offAndWifiOnlyAndAlwaysPoliciesAreEnforced() = runTest {
        val h = Harness(this, policy = defaultPolicy(mode = PrefetchMode.OFF, metered = false))
        h.prefetcher.schedule(listOf(candidate("t1")))
        advanceUntilIdle()
        assertTrue("OFF mode must never prefetch", h.resolved.isEmpty())

        h.policy = defaultPolicy(mode = PrefetchMode.WIFI_ONLY, metered = true)
        h.prefetcher.schedule(listOf(candidate("t1")))
        advanceUntilIdle()
        assertTrue("WIFI_ONLY must skip metered networks", h.resolved.isEmpty())

        h.policy = defaultPolicy(mode = PrefetchMode.ALWAYS, metered = true, dataSaverActive = true)
        h.prefetcher.schedule(listOf(candidate("t1")))
        advanceUntilIdle()
        assertTrue("DataSaver active must always block prefetch", h.resolved.isEmpty())

        h.policy = defaultPolicy(mode = PrefetchMode.ALWAYS, metered = true, dataSaverActive = false, depth = 2)
        h.prefetcher.schedule(listOf(candidate("t1"), candidate("t2")))
        advanceUntilIdle()
        assertEquals(listOf("t1", "t2"), h.resolved)
        assertEquals(listOf("t1" to QueuePrefetcher.METERED_BODY_CAP_BYTES), h.cachedBodies)
    }

    @Test
    fun thermalGuardReducesAndPausesPrefetch() = runTest {
        val h = Harness(this, thermalStatus = PowerManager.THERMAL_STATUS_SEVERE, policy = defaultPolicy(depth = 3))
        h.prefetcher.schedule(listOf(candidate("t1"), candidate("t2")))
        advanceUntilIdle()
        assertTrue("SEVERE thermal must pause prefetch", h.resolved.isEmpty())

        h.thermalStatus = PowerManager.THERMAL_STATUS_MODERATE
        h.prefetcher.schedule(listOf(candidate("t1"), candidate("t2"), candidate("t3")))
        advanceUntilIdle()
        assertEquals("MODERATE thermal reduces depth to 1", listOf("t1"), h.resolved)
        assertEquals(listOf("t1"), h.warmedHead.map { it.first })
        assertTrue("MODERATE thermal skips full-body cache", h.cachedBodies.isEmpty())
    }

    @Test
    fun backgroundBudgetStopsPrefetchWhenExhausted() = runTest {
        var now = 10_000L
        val tightBudget = BackgroundBudget(
            windowMs = 60_000L,
            wifiBytesPerWindow = 1024L * 1024L,
            meteredBytesPerWindow = 512L * 1024L,
            clockMs = { now },
        )
        val h = Harness(
            this,
            nowMs = now,
            budget = tightBudget,
            policy = defaultPolicy(depth = 3),
            headBytes = 512L * 1024L,
            bodyBytes = 512L * 1024L,
        )
        h.prefetcher.schedule(listOf(candidate("t1"), candidate("t2"), candidate("t3")))
        advanceUntilIdle()

        assertEquals(listOf("t1"), h.warmedHead.map { it.first })
        assertEquals(listOf("t1"), h.cachedBodies.map { it.first })
        assertEquals(0L, tightBudget.remaining(metered = false))

        now += 61_000L
        h.nowMs = now
        assertEquals(1024L * 1024L, tightBudget.remaining(metered = false))
    }

    @Test
    fun respectsKeepMsExpiryLosslessPolicyAndSourceCooldown() = runTest {
        val h = Harness(
            this,
            policy = defaultPolicy(
                depth = 3,
                sourcesAvailable = { id -> id != "cooled" },
            ),
            resolver = { c ->
                when (c.trackId) {
                    "short_ttl" -> stream(c.trackId, keepMs = 5_000L, expiresInMs = 5_000L)
                    "expires_before_play" -> stream(c.trackId, keepMs = 120_000L, expiresInMs = 120_000L)
                    "disallowed_lossless" -> stream(c.trackId, allowed = false)
                    else -> stream(c.trackId, manifest = "bWFuaWZlc3Q=")
                }
            },
        )
        h.prefetcher.schedule(
            listOf(
                candidate("short_ttl", waitMs = 30_000L),
                candidate("expires_before_play", waitMs = 180_000L),
                candidate("cooled", waitMs = 200_000L),
            )
        )
        advanceUntilIdle()
        assertEquals(listOf("short_ttl", "expires_before_play"), h.resolved)
        assertTrue(h.warmedHead.isEmpty())
        assertTrue(h.warmedDash.isEmpty())

        h.resolved.clear()
        h.prefetcher.schedule(
            listOf(
                candidate("disallowed_lossless"),
                candidate("dash_ok", waitMs = 60_000L),
            ),
            forceRestart = true,
        )
        advanceUntilIdle()
        assertEquals(listOf("dash_ok"), h.warmedDash)
    }

    @Test
    fun selectUpcomingHandlesRepeatModesHiddenAndLocalFiles() {
        data class FakeTrack(val id: String, val ext: Boolean, val hidden: Boolean = false, val dur: Long = 180_000L)
        val queue = listOf(
            FakeTrack("cur", ext = true),
            FakeTrack("dl1", ext = false, dur = 120_000L),
            FakeTrack("hid", ext = true, hidden = true, dur = 100_000L),
            FakeTrack("ext1", ext = true, dur = 200_000L),
            FakeTrack("ext2", ext = true, dur = 210_000L),
        )

        val linear = QueuePrefetcher.selectUpcoming(
            queue = queue,
            currentIndex = 0,
            depth = 3,
            repeatMode = LocalRepeat.OFF,
            remainingCurrentMs = 90_000L,
            isHidden = { it.hidden },
            toCandidate = { t, wait -> if (t.ext) candidate(t.id, wait) else null },
            durationMs = { it.dur },
        )
        assertEquals(listOf("ext1", "ext2"), linear.map { it.trackId })
        assertEquals(90_000L + 120_000L, linear[0].estimatedWaitMs)
        assertEquals(90_000L + 120_000L + 200_000L, linear[1].estimatedWaitMs)

        val wrapped = QueuePrefetcher.selectUpcoming(
            queue = queue,
            currentIndex = 3,
            depth = 3,
            repeatMode = LocalRepeat.ALL,
            remainingCurrentMs = 30_000L,
            isHidden = { it.hidden },
            toCandidate = { t, wait -> if (t.ext) candidate(t.id, wait) else null },
            durationMs = { it.dur },
        )
        assertEquals(listOf("ext2", "cur"), wrapped.map { it.trackId })

        val repeatOne = QueuePrefetcher.selectUpcoming(
            queue = queue,
            currentIndex = 0,
            depth = 3,
            repeatMode = LocalRepeat.ONE,
            remainingCurrentMs = 30_000L,
            isHidden = { it.hidden },
            toCandidate = { t, wait -> if (t.ext) candidate(t.id, wait) else null },
            durationMs = { it.dur },
        )
        assertTrue(repeatOne.isEmpty())
    }

    @Test
    fun prefetchModeParsingAndClamping() {
        assertEquals(PrefetchMode.WIFI_ONLY, PrefetchMode.parse(null))
        assertEquals(PrefetchMode.WIFI_ONLY, PrefetchMode.parse("unknown"))
        assertEquals(PrefetchMode.OFF, PrefetchMode.parse("off"))
        assertEquals(PrefetchMode.ALWAYS, PrefetchMode.parse("always"))

        assertEquals(1, PrefetchMode.clampDepth(0))
        assertEquals(2, PrefetchMode.clampDepth(2))
        assertEquals(3, PrefetchMode.clampDepth(99))

        assertFalse(PrefetchMode.OFF.allows(metered = false))
        assertTrue(PrefetchMode.WIFI_ONLY.allows(metered = false))
        assertFalse(PrefetchMode.WIFI_ONLY.allows(metered = true))
        assertTrue(PrefetchMode.ALWAYS.allows(metered = true))
    }
}
