package com.example.domain.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import com.example.R
import com.example.data.shizuku.ShizukuManager
import com.example.data.shizuku.ShizukuStatus
import com.example.data.texture.TextureBackupEntry
import com.example.data.texture.TextureBackupManifest
import com.example.data.texture.TextureBackupStore
import com.example.domain.model.GameSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

interface TextureBackend {
    suspend fun applyAndVerify(packageName: String, settings: GameSettings): VerificationItem
    suspend fun restoreAndVerify(packageName: String): VerificationItem
}

@Singleton
class ShizukuTextureEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val shizukuManager: ShizukuManager,
    private val backupStore: TextureBackupStore
) : TextureBackend {

    override suspend fun applyAndVerify(
        packageName: String,
        settings: GameSettings
    ): VerificationItem = withContext(Dispatchers.IO) {
        val candidateDirs = TextureTargets.candidateDirsFor(packageName)
        if (candidateDirs.isEmpty()) {
            return@withContext VerificationItem(
                featureKey = "texture",
                status = VerificationStatus.UNSUPPORTED,
                reason = context.getString(R.string.texture_custom_game_unsupported)
            )
        }

        val shizukuItem = checkShizukuReadyItem()
        if (shizukuItem != null) return@withContext shizukuItem

        if (!settings.textureEnabled || settings.textureLevel <= 0) {
            val existing = backupStore.loadManifest(packageName)
            return@withContext if (existing != null && existing.entries.isNotEmpty()) {
                restoreAndVerify(packageName)
            } else {
                VerificationItem(
                    featureKey = "texture",
                    status = VerificationStatus.APPLIED,
                    reason = context.getString(R.string.texture_restored_verified, 0, 0)
                )
            }
        }

        val discoveredFiles = candidateDirs
            .flatMap { dir -> shizukuManager.listFilesRecursive(dir) }
            .distinct()
            .filter { path ->
                val ext = path.substringAfterLast('.', "").lowercase()
                ext in TextureTargets.DECODABLE_EXTENSIONS
            }
            .take(400)

        val existingManifest = backupStore.loadManifest(packageName)
        val manifestEntriesMap = existingManifest?.entries
            ?.associateBy { it.originalPath }
            ?.toMutableMap()
            ?: mutableMapOf()

        // Include previously backed up paths even if we only scan candidate dirs
        val targetPaths = (discoveredFiles + manifestEntriesMap.keys).distinct()

        if (targetPaths.isEmpty()) {
            return@withContext VerificationItem(
                featureKey = "texture",
                status = VerificationStatus.UNSUPPORTED,
                reason = context.getString(R.string.texture_unsupported_version)
            )
        }

        var decodableCount = 0
        var verifiedCount = 0
        var failedCount = 0

        for (path in targetPaths) {
            val existingBackupEntry = manifestEntriesMap[path]
            val originalBytes = if (existingBackupEntry != null) {
                backupStore.readBackupBytes(packageName, existingBackupEntry)
            } else {
                null
            } ?: run {
                val diskBytes = shizukuManager.readFileBytesChunked(path) ?: return@run null
                if (!isDecodableBitmap(diskBytes)) return@run null
                diskBytes
            }

            if (originalBytes == null) continue
            decodableCount += 1

            val backupEntry = backupStore.ensureOriginalBackup(
                packageName = packageName,
                originalPath = path,
                originalBytes = originalBytes
            )

            val transformedBytes = transformImageBytes(
                originalBytes = originalBytes,
                extension = path.substringAfterLast('.', "png").lowercase(),
                level = settings.textureLevel,
                sharpPixels = settings.sharpPixels,
                sharpDistance = settings.sharpDistance
            )

            if (transformedBytes == null) {
                failedCount += 1
                manifestEntriesMap[path] = backupEntry
                continue
            }

            val expectedSha = TextureBackupStore.sha256Hex(transformedBytes)
            val written = shizukuManager.writeFileBytesChunked(path, transformedBytes)
            if (!written) {
                failedCount += 1
                manifestEntriesMap[path] = backupEntry
                continue
            }

            // Read back and verify SHA-256
            val readBack = shizukuManager.readFileBytesChunked(path)
            val actualSha = readBack?.let { TextureBackupStore.sha256Hex(it) }
            if (actualSha == expectedSha) {
                verifiedCount += 1
                manifestEntriesMap[path] = backupEntry.copy(modifiedSha256 = expectedSha)
            } else {
                failedCount += 1
                manifestEntriesMap[path] = backupEntry
            }
        }

        if (decodableCount == 0) {
            return@withContext VerificationItem(
                featureKey = "texture",
                status = VerificationStatus.UNSUPPORTED,
                reason = context.getString(R.string.texture_unsupported_version)
            )
        }

        backupStore.saveManifest(
            TextureBackupManifest(
                packageName = packageName,
                updatedAtMs = System.currentTimeMillis(),
                entries = manifestEntriesMap.values.toList()
            )
        )

        return@withContext when {
            verifiedCount == decodableCount -> VerificationItem(
                featureKey = "texture",
                status = VerificationStatus.APPLIED,
                reason = context.getString(
                    R.string.texture_applied_verified,
                    verifiedCount,
                    decodableCount
                ),
                detail = "SHA-256 OK"
            )

            verifiedCount > 0 -> VerificationItem(
                featureKey = "texture",
                status = VerificationStatus.PARTIAL,
                reason = context.getString(
                    R.string.texture_partial_verified,
                    verifiedCount,
                    decodableCount,
                    "$failedCount failed"
                ),
                fixAction = VerificationFixAction.NONE_RETRY
            )

            else -> VerificationItem(
                featureKey = "texture",
                status = VerificationStatus.FAILED,
                reason = context.getString(R.string.texture_write_failed, failedCount, decodableCount),
                fixAction = VerificationFixAction.NONE_RETRY
            )
        }
    }

    override suspend fun restoreAndVerify(packageName: String): VerificationItem =
        withContext(Dispatchers.IO) {
            val manifest = backupStore.loadManifest(packageName)
            if (manifest == null || manifest.entries.isEmpty()) {
                return@withContext VerificationItem(
                    featureKey = "texture",
                    status = VerificationStatus.NOT_VERIFIED,
                    reason = context.getString(R.string.texture_no_backup_found)
                )
            }

            val shizukuItem = checkShizukuReadyItem()
            if (shizukuItem != null) return@withContext shizukuItem

            var restoredVerified = 0
            val total = manifest.entries.size
            val remaining = mutableListOf<TextureBackupEntry>()

            for (entry in manifest.entries) {
                val backupBytes = backupStore.readBackupBytes(packageName, entry)
                if (backupBytes == null) {
                    remaining += entry
                    continue
                }
                val wrote = shizukuManager.writeFileBytesChunked(entry.originalPath, backupBytes)
                val readBack = if (wrote) shizukuManager.readFileBytesChunked(entry.originalPath) else null
                val actualSha = readBack?.let { TextureBackupStore.sha256Hex(it) }
                if (actualSha == entry.originalSha256) {
                    restoredVerified += 1
                } else {
                    remaining += entry
                }
            }

            if (remaining.isEmpty()) {
                backupStore.clearManifest(packageName)
                VerificationItem(
                    featureKey = "texture",
                    status = VerificationStatus.APPLIED,
                    reason = context.getString(
                        R.string.texture_restored_verified,
                        restoredVerified,
                        total
                    ),
                    detail = "SHA-256 OK"
                )
            } else {
                backupStore.saveManifest(
                    manifest.copy(
                        updatedAtMs = System.currentTimeMillis(),
                        entries = remaining
                    )
                )
                VerificationItem(
                    featureKey = "texture",
                    status = if (restoredVerified > 0) VerificationStatus.PARTIAL else VerificationStatus.FAILED,
                    reason = context.getString(
                        R.string.texture_partial_verified,
                        restoredVerified,
                        total,
                        "${remaining.size} pending"
                    ),
                    fixAction = VerificationFixAction.NONE_RETRY
                )
            }
        }

    private fun checkShizukuReadyItem(): VerificationItem? {
        return when (shizukuManager.refreshStatus()) {
            ShizukuStatus.NOT_INSTALLED -> VerificationItem(
                featureKey = "texture",
                status = VerificationStatus.FAILED,
                reason = context.getString(R.string.shizuku_not_installed),
                fixAction = VerificationFixAction.INSTALL_OR_OPEN_SHIZUKU
            )
            ShizukuStatus.NOT_RUNNING -> VerificationItem(
                featureKey = "texture",
                status = VerificationStatus.FAILED,
                reason = context.getString(R.string.shizuku_not_running),
                fixAction = VerificationFixAction.WIRELESS_DEBUGGING_HELP
            )
            ShizukuStatus.NO_PERMISSION -> VerificationItem(
                featureKey = "texture",
                status = VerificationStatus.FAILED,
                reason = context.getString(R.string.shizuku_no_permission),
                fixAction = VerificationFixAction.REQUEST_SHIZUKU_PERMISSION
            )
            ShizukuStatus.READY -> null
        }
    }

    private fun isDecodableBitmap(bytes: ByteArray): Boolean {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        return opts.outWidth > 0 && opts.outHeight > 0
    }

    private fun transformImageBytes(
        originalBytes: ByteArray,
        extension: String,
        level: Int,
        sharpPixels: Boolean,
        sharpDistance: Boolean
    ): ByteArray? {
        val src = BitmapFactory.decodeByteArray(originalBytes, 0, originalBytes.size)
            ?: return null
        val w = src.width
        val h = src.height
        if (w <= 0 || h <= 0) {
            src.recycle()
            return null
        }

        val ratio = when (level) {
            1 -> 0.50f
            2 -> 0.25f
            3 -> 0.12f
            else -> 0.06f
        }

        val transformed = try {
            if (!sharpDistance) {
                val dw = max(4, (w * ratio).roundToInt())
                val dh = max(4, (h * ratio).roundToInt())
                val small = Bitmap.createScaledBitmap(src, dw, dh, !sharpPixels)
                val quantized = if (level >= 2) quantizePalette(small, level) else small
                if (quantized !== small) small.recycle()
                val up = Bitmap.createScaledBitmap(quantized, w, h, !sharpPixels)
                quantized.recycle()
                up
            } else {
                val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                val bands = 4
                val bandH = max(1, h / bands)
                for (b in 0 until bands) {
                    val yStart = b * bandH
                    val yEnd = if (b == bands - 1) h else (b + 1) * bandH
                    val bandRatio = (ratio * (0.7f + b * 0.55f)).coerceIn(0.04f, 0.85f)
                    val dw = max(4, (w * bandRatio).roundToInt())
                    val dh = max(4, (h * bandRatio).roundToInt())
                    val small = Bitmap.createScaledBitmap(src, dw, dh, !sharpPixels)
                    val quantized = if (level >= 2) quantizePalette(small, level) else small
                    if (quantized !== small) small.recycle()
                    val up = Bitmap.createScaledBitmap(quantized, w, h, !sharpPixels)
                    quantized.recycle()
                    canvas.save()
                    canvas.clipRect(0, yStart, w, yEnd)
                    canvas.drawBitmap(up, 0f, 0f, null)
                    canvas.restore()
                    up.recycle()
                }
                out
            }
        } finally {
            src.recycle()
        }

        val outStream = ByteArrayOutputStream()
        val format = when (extension) {
            "jpg", "jpeg" -> Bitmap.CompressFormat.JPEG
            "webp" -> Bitmap.CompressFormat.WEBP_LOSSY
            else -> Bitmap.CompressFormat.PNG
        }
        val quality = if (format == Bitmap.CompressFormat.PNG) 100 else 85
        val ok = transformed.compress(format, quality, outStream)
        transformed.recycle()
        return if (ok) outStream.toByteArray() else null
    }

    private fun quantizePalette(bitmap: Bitmap, level: Int): Bitmap {
        val step = when (level) {
            2 -> 16
            3 -> 32
            else -> 48
        }
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val a = Color.alpha(c)
            val r = (Color.red(c) / step) * step
            val g = (Color.green(c) / step) * step
            val b = (Color.blue(c) / step) * step
            pixels[i] = Color.argb(a, r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }
}
