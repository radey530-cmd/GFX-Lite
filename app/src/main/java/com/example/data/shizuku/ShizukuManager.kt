package com.example.data.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.RemoteException
import com.example.BuildConfig
import com.example.shizuku.GfxShellUserService
import com.example.shizuku.IGfxShellService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

enum class ShizukuStatus {
    NOT_INSTALLED,
    NOT_RUNNING,
    NO_PERMISSION,
    READY
}

data class ShellExecResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String
) {
    val isSuccess: Boolean get() = exitCode == 0
}

@Singleton
class ShizukuManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        const val REQUEST_CODE_SHIZUKU = 4102
    }

    private val _status = MutableStateFlow(computeCurrentStatus())
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    private val bindMutex = Mutex()
    private var service: IGfxShellService? = null
    private var pendingBindDeferred: CompletableDeferred<IGfxShellService?>? = null

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(context.packageName, GfxShellUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("gfx_shell")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val resolved = if (binder != null && binder.pingBinder()) {
                IGfxShellService.Stub.asInterface(binder)
            } else {
                null
            }
            service = resolved
            pendingBindDeferred?.complete(resolved)
            pendingBindDeferred = null
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            pendingBindDeferred?.complete(null)
            pendingBindDeferred = null
            refreshStatus()
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatus()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        service = null
        pendingBindDeferred?.complete(null)
        pendingBindDeferred = null
        refreshStatus()
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_CODE_SHIZUKU) {
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    refreshStatus()
                } else {
                    _status.value = computeCurrentStatus()
                }
            }
        }

    init {
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
        }
    }

    fun refreshStatus(): ShizukuStatus {
        val current = computeCurrentStatus()
        _status.value = current
        return current
    }

    private fun computeCurrentStatus(): ShizukuStatus {
        if (!isShizukuInstalled()) return ShizukuStatus.NOT_INSTALLED
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!alive) return ShizukuStatus.NOT_RUNNING
        val granted = runCatching {
            !Shizuku.isPreV11() &&
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        return if (granted) ShizukuStatus.READY else ShizukuStatus.NO_PERMISSION
    }

    fun isShizukuInstalled(): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    SHIZUKU_PACKAGE,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            }
            true
        }.getOrDefault(false)
    }

    fun requestPermission(): Result<Unit> {
        return runCatching {
            val statusNow = refreshStatus()
            if (statusNow == ShizukuStatus.NO_PERMISSION) {
                Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
            }
        }
    }

    fun openShizukuAppOrStore(): Result<Unit> {
        return runCatching {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
            } else {
                val storeIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=$SHIZUKU_PACKAGE")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(storeIntent)
            }
        }
    }

    suspend fun getServiceOrNull(): IGfxShellService? = withContext(Dispatchers.IO) {
        if (refreshStatus() != ShizukuStatus.READY) return@withContext null

        val existing = service
        if (existing != null && existing.asBinder().pingBinder()) {
            return@withContext existing
        }

        bindMutex.withLock {
            val recheck = service
            if (recheck != null && recheck.asBinder().pingBinder()) {
                return@withLock recheck
            }

            val deferred = CompletableDeferred<IGfxShellService?>()
            pendingBindDeferred = deferred
            try {
                Shizuku.bindUserService(userServiceArgs, serviceConnection)
            } catch (e: SecurityException) {
                pendingBindDeferred = null
                refreshStatus()
                return@withLock null
            } catch (t: Throwable) {
                pendingBindDeferred = null
                return@withLock null
            }

            withTimeoutOrNull(4_000L) {
                deferred.await()
            } ?: run {
                pendingBindDeferred = null
                null
            }
        }
    }

    suspend fun execShell(command: String): Result<ShellExecResult> = withContext(Dispatchers.IO) {
        val currentStatus = refreshStatus()
        if (currentStatus != ShizukuStatus.READY) {
            return@withContext Result.failure(
                IllegalStateException("Shizuku status is $currentStatus")
            )
        }

        val bound = getServiceOrNull()
            ?: return@withContext Result.failure(
                RemoteException("Unable to bind Shizuku UserService")
            )

        try {
            val bundle = bound.execCommand(command)
            val exitCode = bundle.getInt(GfxShellUserService.KEY_EXIT_CODE, -1)
            val stdout = bundle.getString(GfxShellUserService.KEY_STDOUT, "")
            val stderr = bundle.getString(GfxShellUserService.KEY_STDERR, "")
            Result.success(ShellExecResult(exitCode = exitCode, stdout = stdout, stderr = stderr))
        } catch (e: RemoteException) {
            // Binder died mid-call: clear cached service and retry once
            service = null
            val rebound = getServiceOrNull()
            if (rebound != null) {
                runCatching {
                    val bundle = rebound.execCommand(command)
                    ShellExecResult(
                        exitCode = bundle.getInt(GfxShellUserService.KEY_EXIT_CODE, -1),
                        stdout = bundle.getString(GfxShellUserService.KEY_STDOUT, ""),
                        stderr = bundle.getString(GfxShellUserService.KEY_STDERR, "")
                    )
                }
            } else {
                refreshStatus()
                Result.failure(e)
            }
        } catch (e: SecurityException) {
            refreshStatus()
            Result.failure(e)
        } catch (e: IOException) {
            Result.failure(e)
        }
    }

    suspend fun readTextFile(path: String): String? = withContext(Dispatchers.IO) {
        val bound = getServiceOrNull() ?: return@withContext null
        runCatching {
            bound.readFileText(path)
        }.onFailure {
            if (it is RemoteException) {
                service = null
                refreshStatus()
            }
        }.getOrNull()
    }

    suspend fun listFilesRecursive(directory: String): List<String> = withContext(Dispatchers.IO) {
        val bound = getServiceOrNull() ?: return@withContext emptyList()
        runCatching {
            val bundle = bound.listFilesRecursive(directory)
            bundle.getStringArrayList(GfxShellUserService.KEY_PATHS)?.toList().orEmpty()
        }.onFailure {
            if (it is RemoteException) {
                service = null
                refreshStatus()
            }
        }.getOrDefault(emptyList())
    }

    suspend fun readFileBytesChunked(path: String, maxBytes: Long = 12L * 1024L * 1024L): ByteArray? =
        withContext(Dispatchers.IO) {
            val bound = getServiceOrNull() ?: return@withContext null
            runCatching {
                val totalLength = bound.getFileLength(path)
                if (totalLength < 0L || totalLength > maxBytes) return@runCatching null
                if (totalLength == 0L) return@runCatching ByteArray(0)

                val chunkSize = 256 * 1024
                val out = java.io.ByteArrayOutputStream(totalLength.toInt())
                var offset = 0L
                while (offset < totalLength) {
                    val toRead = minOf(chunkSize.toLong(), totalLength - offset).toInt()
                    val chunk = bound.readFileChunk(path, offset, toRead)
                        ?: return@runCatching null
                    if (chunk.isEmpty()) break
                    out.write(chunk)
                    offset += chunk.size
                }
                if (out.size().toLong() == totalLength) out.toByteArray() else null
            }.onFailure {
                if (it is RemoteException) {
                    service = null
                    refreshStatus()
                }
            }.getOrNull()
        }

    suspend fun writeFileBytesChunked(path: String, data: ByteArray): Boolean =
        withContext(Dispatchers.IO) {
            val bound = getServiceOrNull() ?: return@withContext false
            runCatching {
                val chunkSize = 256 * 1024
                if (data.isEmpty()) {
                    return@runCatching bound.writeFileChunk(path, 0L, ByteArray(0), true)
                }
                var offset = 0
                while (offset < data.size) {
                    val end = minOf(offset + chunkSize, data.size)
                    val slice = data.copyOfRange(offset, end)
                    val ok = bound.writeFileChunk(
                        path,
                        offset.toLong(),
                        slice,
                        offset == 0
                    )
                    if (!ok) return@runCatching false
                    offset = end
                }
                true
            }.onFailure {
                if (it is RemoteException) {
                    service = null
                    refreshStatus()
                }
            }.getOrDefault(false)
        }

    fun unbindIfNeeded() {
        runCatching {
            if (service != null) {
                Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
                service = null
            }
        }
    }
}
