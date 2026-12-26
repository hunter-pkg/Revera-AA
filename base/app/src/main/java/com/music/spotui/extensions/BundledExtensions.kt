package com.music.spotui.extensions

import android.content.Context
import app.myspoti.extensions.ExtensionPackage
import app.myspoti.extensions.Origin
import app.myspoti.extensions.Snapshot
import app.myspoti.host.android.AppLog
import java.io.File

internal object BundledExtensions {
    private const val ASSET_DIR = "bundled_extensions"
    private const val SEEDED_FILE = ".bundled_seeded"

    fun seedIfNeeded(context: Context, dir: File) {
        val names = runCatching { context.assets.list(ASSET_DIR)?.filter { it.endsWith(".zip") }.orEmpty() }.getOrDefault(emptyList())
        if (names.isEmpty()) return
        val seededFile = File(dir, SEEDED_FILE)
        val seeded = runCatching { seededFile.readLines().map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet() }.getOrDefault(mutableSetOf())
        var changed = false
        for (name in names) {
            runCatching {
                val zip = context.assets.open("$ASSET_DIR/$name").use { it.readBytes() }
                val pkg = ExtensionPackage.read(zip)
                val m = pkg.manifest
                val id = m.id
                val existing = Extensions.registry.value.find(id)
                if (existing == null) {
                    if (id in seeded) return@runCatching
                    val folder = File(dir, id).apply { mkdirs() }
                    Extensions.writeBytesAtomically(File(folder, "package.zip"), zip)
                    Extensions.packages[id] = pkg
                    val origin = Origin(repo = "hunter-pkg/ima-flow", ref = "v${m.version}", tag = true, asset = true)
                    val entry = InstalledExtension(
                        id = id, name = m.name, version = m.version, versionCode = m.versionCode,
                        author = m.author, sha256 = pkg.sha256, granted = Grants.keys(m),
                        enabled = false, installedAt = System.currentTimeMillis(), source = "Built-in",
                        origin = origin, accepted = Snapshot.of(m, origin.repo, pkg.script, origin),
                    )
                    Extensions.update { r -> r.put(entry).firstOnInstall(id, m) }
                    Extensions.log(id, "bundled ${m.version} ready (off by default)")
                    seeded.add(id); changed = true
                } else if (existing.versionCode < m.versionCode) {
                    val folder = File(dir, id).apply { mkdirs() }
                    Extensions.writeBytesAtomically(File(folder, "package.zip"), zip)
                    File(folder, "staging.zip").delete()
                    Extensions.packages[id] = pkg
                    val origin = existing.origin ?: Origin(repo = "hunter-pkg/ima-flow", ref = "v${m.version}", tag = true, asset = true)
                    val updated = existing.copy(
                        name = m.name, version = m.version, versionCode = m.versionCode,
                        author = m.author, sha256 = pkg.sha256, granted = Grants.keys(m),
                        origin = origin, accepted = Snapshot.of(m, origin.repo, pkg.script, origin),
                        pendingUpdate = null,
                    )
                    Extensions.update { r -> r.put(updated) }
                    Extensions.log(id, "bundled update ${existing.version} -> ${m.version}")
                    if (seeded.add(id)) changed = true
                } else if (seeded.add(id)) changed = true
            }.onFailure { AppLog.d("ext: bundled $name skipped: ${it.message}") }
        }
        if (changed) runCatching { writeAtomically(seededFile, seeded.joinToString("\n", postfix = "\n")) }
    }
}
