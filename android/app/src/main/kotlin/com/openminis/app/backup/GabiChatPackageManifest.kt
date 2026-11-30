package com.openminis.app.backup

import java.io.File
import java.util.UUID

/**
 * Gera `manifest.json` (sem criptografia) para um pacote do chat da Gabi.
 *
 * O leitor do Tama exige o manifesto: `format` com a versão suportada,
 * `categories` e o hash SHA-256 de cada arquivo em `integrity`. Pacotes sem
 * criptografia não precisam de MAC. O manifesto é o último arquivo escrito e
 * fica de fora do próprio hash, como no exportador do Tama.
 */
object GabiChatPackageManifest {

    fun build(
        root: File,
        messages: Int,
        appVersion: String,
        nowMillis: Long = System.currentTimeMillis(),
        backupId: String = UUID.randomUUID().toString(),
    ): BackupManifest {
        val base = root.canonicalFile
        val files = base.walkTopDown()
            .filter { it.isFile && it.name != "manifest.json" }
            .toList()
        val integrity = files.associate { file ->
            file.relativeTo(base).path.replace(File.separatorChar, '/') to
                BackupBlobStore.sha256OfFile(file)
        }
        val bytes = files.sumOf { it.length() }
        return BackupManifest(
            createdAt = GabiChatBackupMapper.iso8601(nowMillis),
            snapshotAt = GabiChatBackupMapper.iso8601(nowMillis),
            app = BackupManifest.AppInfo(platform = "android", version = appVersion, build = "?"),
            deviceName = "GabiTama",
            backupId = backupId,
            categories = mapOf(
                BackupCategory.CHATS.key to BackupManifest.CategoryStat(
                    entries = messages,
                    bytes = bytes,
                    encrypted = false,
                    messages = messages,
                    files = null,
                ),
            ),
            integrity = integrity,
        )
    }

    fun write(root: File, messages: Int, appVersion: String, nowMillis: Long = System.currentTimeMillis()): BackupManifest {
        val manifest = build(root, messages, appVersion, nowMillis)
        File(root, "manifest.json").writeText(
            BackupFormat.json.encodeToString(BackupManifest.serializer(), manifest),
            Charsets.UTF_8,
        )
        return manifest
    }
}
