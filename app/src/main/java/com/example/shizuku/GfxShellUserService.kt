package com.example.shizuku

import android.os.Bundle
import androidx.annotation.Keep
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

@Keep
class GfxShellUserService : IGfxShellService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun execCommand(command: String): Bundle {
        val bundle = Bundle()
        return try {
            val process = ProcessBuilder("sh", "-c", command).start()
            val stdoutBuilder = StringBuilder()
            val stderrBuilder = StringBuilder()

            val outThread = Thread {
                runCatching {
                    process.inputStream.bufferedReader().use { reader ->
                        stdoutBuilder.append(reader.readText())
                    }
                }
            }
            val errThread = Thread {
                runCatching {
                    process.errorStream.bufferedReader().use { reader ->
                        stderrBuilder.append(reader.readText())
                    }
                }
            }
            outThread.start()
            errThread.start()

            val finished = process.waitFor(10, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
            }
            outThread.join(1000)
            errThread.join(1000)

            bundle.putInt(KEY_EXIT_CODE, if (finished) process.exitValue() else -1)
            bundle.putString(KEY_STDOUT, stdoutBuilder.toString())
            bundle.putString(
                KEY_STDERR,
                if (finished) stderrBuilder.toString() else "Command timed out"
            )
            bundle
        } catch (t: Throwable) {
            bundle.putInt(KEY_EXIT_CODE, -1)
            bundle.putString(KEY_STDOUT, "")
            bundle.putString(KEY_STDERR, t.message ?: t.javaClass.simpleName)
            bundle
        }
    }

    override fun readFileText(path: String): String? {
        return runCatching {
            val file = File(path)
            if (file.exists() && file.canRead()) {
                file.readText()
            } else {
                null
            }
        }.getOrNull()
    }

    override fun listFilesRecursive(directory: String): Bundle {
        val bundle = Bundle()
        val paths = ArrayList<String>()
        runCatching {
            val root = File(directory)
            if (root.exists() && root.isDirectory) {
                root.walkTopDown()
                    .filter { it.isFile }
                    .forEach { paths.add(it.absolutePath) }
            }
        }
        bundle.putStringArrayList(KEY_PATHS, paths)
        return bundle
    }

    override fun readFileChunk(path: String, offset: Long, length: Int): ByteArray? {
        return runCatching {
            val file = File(path)
            if (!file.exists() || !file.canRead()) return null
            RandomAccessFile(file, "r").use { raf ->
                val remaining = (raf.length() - offset).coerceAtLeast(0L)
                val toRead = minOf(length.toLong(), remaining).toInt()
                if (toRead <= 0) return ByteArray(0)
                val buffer = ByteArray(toRead)
                raf.seek(offset)
                raf.readFully(buffer)
                buffer
            }
        }.getOrNull()
    }

    override fun writeFileChunk(
        path: String,
        offset: Long,
        data: ByteArray,
        truncate: Boolean
    ): Boolean {
        return runCatching {
            val file = File(path)
            file.parentFile?.mkdirs()
            RandomAccessFile(file, "rw").use { raf ->
                if (truncate && offset == 0L) {
                    raf.setLength(0L)
                }
                raf.seek(offset)
                raf.write(data)
            }
            true
        }.getOrDefault(false)
    }

    override fun getFileLength(path: String): Long {
        return runCatching {
            val file = File(path)
            if (file.exists() && file.isFile) file.length() else -1L
        }.getOrDefault(-1L)
    }

    companion object {
        const val KEY_EXIT_CODE = "exitCode"
        const val KEY_STDOUT = "stdout"
        const val KEY_STDERR = "stderr"
        const val KEY_PATHS = "paths"
    }
}
