package com.example.data.texture

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class TextureBackupEntry(
    val originalPath: String,
    val backupFileName: String,
    val originalSha256: String,
    val modifiedSha256: String = "",
    val byteLength: Long,
    val createdAtMs: Long
)

@Serializable
data class TextureBackupManifest(
    val packageName: String,
    val updatedAtMs: Long,
    val entries: List<TextureBackupEntry>
)

@Singleton
class TextureBackupStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json
) {
    private fun packageBackupDir(packageName: String): File {
        val safePkg = packageName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(File(context.filesDir, "texture_backups"), safePkg).apply {
            mkdirs()
        }
    }

    private fun manifestFile(packageName: String): File =
        File(packageBackupDir(packageName), "manifest.json")

    suspend fun loadManifest(packageName: String): TextureBackupManifest? =
        withContext(Dispatchers.IO) {
            val file = manifestFile(packageName)
            if (!file.exists()) return@withContext null
            runCatching {
                json.decodeFromString<TextureBackupManifest>(file.readText())
            }.getOrNull()
        }

    suspend fun saveManifest(manifest: TextureBackupManifest) = withContext(Dispatchers.IO) {
        val file = manifestFile(manifest.packageName)
        file.writeText(json.encodeToString(manifest))
    }

    suspend fun ensureOriginalBackup(
        packageName: String,
        originalPath: String,
        originalBytes: ByteArray
    ): TextureBackupEntry = withContext(Dispatchers.IO) {
        val existingManifest = loadManifest(packageName)
        val existingEntry = existingManifest?.entries?.firstOrNull { it.originalPath == originalPath }
        val dir = packageBackupDir(packageName)

        if (existingEntry != null) {
            val backupFile = File(dir, existingEntry.backupFileName)
            if (backupFile.exists()) {
                val backupBytes = backupFile.readBytes()
                if (sha256Hex(backupBytes) == existingEntry.originalSha256) {
                    return@withContext existingEntry
                }
            }
        }

        val sha = sha256Hex(originalBytes)
        val safeName = "orig_${sha.take(16)}_${File(originalPath).name.replace(Regex("[^a-zA-Z0-9._-]"), "_")}"
        val backupFile = File(dir, safeName)
        backupFile.writeBytes(originalBytes)

        TextureBackupEntry(
            originalPath = originalPath,
            backupFileName = safeName,
            originalSha256 = sha,
            byteLength = originalBytes.size.toLong(),
            createdAtMs = System.currentTimeMillis()
        )
    }

    suspend fun readBackupBytes(packageName: String, entry: TextureBackupEntry): ByteArray? =
        withContext(Dispatchers.IO) {
            val file = File(packageBackupDir(packageName), entry.backupFileName)
            if (!file.exists()) return@withContext null
            val bytes = file.readBytes()
            if (sha256Hex(bytes) == entry.originalSha256) bytes else null
        }

    suspend fun clearManifest(packageName: String) = withContext(Dispatchers.IO) {
        val dir = packageBackupDir(packageName)
        dir.deleteRecursively()
    }

    companion object {
        fun sha256Hex(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            val sb = StringBuilder(digest.size * 2)
            for (b in digest) {
                sb.append(String.format("%02x", b))
            }
            return sb.toString()
        }
    }
}
