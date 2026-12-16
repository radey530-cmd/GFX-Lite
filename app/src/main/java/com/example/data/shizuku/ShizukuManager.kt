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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

enum class ShizukuStatus {
    NOT_INSTALLED,
    NOT_RUNNING,
    NO_PERMISSION,
    READY
}

data class ShizukuLiveState(
    val installed: Boolean = false,
    val binderAlive: Boolean = false,
    val preV11: Boolean = false,
    val permissionGranted: Boolean = false,
    val userServiceConnected: Boolean = false,
    val shizukuVersion: Int? = null,
    val serverUid: Int? = null,
    val lastException: String? = null,
    val status: ShizukuStatus = ShizukuStatus.NOT_INSTALLED
)

sealed class ShizukuReadyResult {
    data class Connected(val service: IGfxShellService) : ShizukuReadyResult()
    data object NotInstalled : ShizukuReadyResult()
    data object BinderNotReceived : ShizukuReadyResult()
    data object PreV11Unsupported : ShizukuReadyResult()
    data object PermissionMissing : ShizukuReadyResult()
    data class BindFailed(val reason: String) : ShizukuReadyResult()
}

class ShizukuNotInstalledException : IllegalStateException("Shizuku package is not installed")
class ShizukuBinderNotReceivedException : IllegalStateException("Shizuku binder not received (pingBinder=false)")
class ShizukuPreV11Exception : IllegalStateException("Shizuku version is older than v11")
class ShizukuPermissionMissingException : SecurityException("Shizuku permission not granted")
class ShizukuBindFailedException(message: String) : RemoteException(message)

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
        const val DEFAULT_AWAIT_TIMEOUT_MS = 5_000L
    }

    fun formatString(resId: Int, vararg args: Any): String {
        return if (args.isEmpty()) {
            context.getString(resId)
        } else {
            context.getString(resId, *args)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bindMutex = Mutex()
    private val pendingLock = Any()
    private val listenersRegistered = AtomicBoolean(false)

    @Volatile
    private var service: IGfxShellService? = null

    @Volatile
    private var lastExceptionMessage: String? = null

    private var pendingBindDeferred: CompletableDeferred<IGfxShellService?>? = null

    private val _liveState = MutableStateFlow(ShizukuLiveState())
    val liveState: StateFlow<ShizukuLiveState> = _liveState.asStateFlow()

    private val _status = MutableStateFlow(ShizukuStatus.NOT_INSTALLED)
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(context.packageName, GfxShellUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shell")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val resolved = if (binder != null && binder.pingBinder()) {
                IGfxShellService.Stub.asInterface(binder)
            } else {
                lastExceptionMessage = "onServiceConnected received null or dead binder"
                null
            }
            service = resolved
            if (resolved != null) {
                lastExceptionMessage = null
            }
            completePendingBind(resolved)
            publishLiveState()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            lastExceptionMessage = "UserService disconnected (${name?.shortClassName ?: "shell"})"
            completePendingBind(null)
            val snapshot = publishLiveState()
            if (snapshot.binderAlive && !snapshot.preV11 && snapshot.permissionGranted) {
                scope.launch {
                    awaitReady(DEFAULT_AWAIT_TIMEOUT_MS)
                }
            }
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        lastExceptionMessage = null
        val snapshot = publishLiveState()
        if (snapshot.binderAlive && !snapshot.preV11 && snapshot.permissionGranted && !snapshot.userServiceConnected) {
            scope.launch {
                awaitReady(DEFAULT_AWAIT_TIMEOUT_MS)
            }
        }
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        service = null
        lastExceptionMessage = "Shizuku binder died (onBinderDead)"
        completePendingBind(null)
        publishLiveState()
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_CODE_SHIZUKU) {
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    lastExceptionMessage = null
                    val snapshot = publishLiveState()
                    if (snapshot.binderAlive && !snapshot.preV11 && snapshot.permissionGranted) {
                        scope.launch {
                            awaitReady(DEFAULT_AWAIT_TIMEOUT_MS)
                        }
                    }
                } else {
                    lastExceptionMessage = "Shizuku permission denied (result=$grantResult)"
                    publishLiveState()
                }
            }
        }

    init {
        registerListeners()
        publishLiveState()
    }

    fun registerListeners() {
        if (listenersRegistered.compareAndSet(false, true)) {
            runCatching {
                Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
                Shizuku.addBinderDeadListener(binderDeadListener)
                Shizuku.addRequestPermissionResultListener(permissionResultListener)
            }.onFailure { err ->
                listenersRegistered.set(false)
                recordException("registerListeners", err)
            }
        }
    }

    fun unregisterListeners() {
        if (listenersRegistered.compareAndSet(true, false)) {
            runCatching {
                Shizuku.removeBinderReceivedListener(binderReceivedListener)
                Shizuku.removeBinderDeadListener(binderDeadListener)
                Shizuku.removeRequestPermissionResultListener(permissionResultListener)
            }
        }
    }

    fun refreshStatus(): ShizukuStatus {
        registerListeners()
        val snapshot = publishLiveState()
        if (snapshot.binderAlive && !snapshot.preV11 && snapshot.permissionGranted && !snapshot.userServiceConnected) {
            scope.launch {
                awaitReady(DEFAULT_AWAIT_TIMEOUT_MS)
            }
        }
        return snapshot.status
    }

    suspend fun recheckAndBind(): ShizukuReadyResult {
        registerListeners()
        return awaitReady(DEFAULT_AWAIT_TIMEOUT_MS)
    }

    private fun publishLiveState(): ShizukuLiveState {
        val binderAlive = try {
            Shizuku.pingBinder()
        } catch (t: Throwable) {
            recordException("pingBinder", t)
            false
        }

        val installed = binderAlive || isShizukuInstalled()

        val preV11 = if (binderAlive) {
            try {
                Shizuku.isPreV11()
            } catch (t: Throwable) {
                recordException("isPreV11", t)
                false
            }
        } else {
            false
        }

        val permissionGranted = if (binderAlive && !preV11) {
            try {
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            } catch (t: Throwable) {
                recordException("checkSelfPermission", t)
                false
            }
        } else {
            false
        }

        val version = if (binderAlive) {
            runCatching { Shizuku.getVersion() }.getOrNull()
        } else {
            null
        }

        val uid = if (binderAlive) {
            runCatching { Shizuku.getUid() }.getOrNull()
        } else {
            null
        }

        val currentService = service
        val serviceConnected = binderAlive &&
            permissionGranted &&
            currentService != null &&
            runCatching { currentService.asBinder().pingBinder() }.getOrDefault(false)

        if (!serviceConnected && currentService != null && (!binderAlive || !permissionGranted)) {
            service = null
        }

        val derivedStatus = when {
            !installed -> ShizukuStatus.NOT_INSTALLED
            !binderAlive -> ShizukuStatus.NOT_RUNNING
            preV11 || !permissionGranted -> ShizukuStatus.NO_PERMISSION
            else -> ShizukuStatus.READY
        }

        val snapshot = ShizukuLiveState(
            installed = installed,
            binderAlive = binderAlive,
            preV11 = preV11,
            permissionGranted = permissionGranted,
            userServiceConnected = serviceConnected,
            shizukuVersion = version,
            serverUid = uid,
            lastException = lastExceptionMessage,
            status = derivedStatus
        )
        _liveState.value = snapshot
        _status.value = derivedStatus
        return snapshot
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
            registerListeners()
            val snapshot = publishLiveState()
            if (snapshot.binderAlive && !snapshot.preV11 && !snapshot.permissionGranted) {
                Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
            }
        }.onFailure { err ->
            recordException("requestPermission", err)
            publishLiveState()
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

    suspend fun awaitReady(timeoutMs: Long = DEFAULT_AWAIT_TIMEOUT_MS): ShizukuReadyResult =
        withContext(Dispatchers.IO) {
            registerListeners()
            val initial = publishLiveState()
            when {
                !initial.installed -> return@withContext ShizukuReadyResult.NotInstalled
                !initial.binderAlive -> return@withContext ShizukuReadyResult.BinderNotReceived
                initial.preV11 -> return@withContext ShizukuReadyResult.PreV11Unsupported
                !initial.permissionGranted -> return@withContext ShizukuReadyResult.PermissionMissing
            }

            val existing = service
            if (existing != null && runCatching { existing.asBinder().pingBinder() }.getOrDefault(false)) {
                publishLiveState()
                return@withContext ShizukuReadyResult.Connected(existing)
            }

            bindMutex.withLock {
                val latest = publishLiveState()
                when {
                    !latest.installed -> return@withLock ShizukuReadyResult.NotInstalled
                    !latest.binderAlive -> return@withLock ShizukuReadyResult.BinderNotReceived
                    latest.preV11 -> return@withLock ShizukuReadyResult.PreV11Unsupported
                    !latest.permissionGranted -> return@withLock ShizukuReadyResult.PermissionMissing
                }

                val recheck = service
                if (recheck != null && runCatching { recheck.asBinder().pingBinder() }.getOrDefault(false)) {
                    publishLiveState()
                    return@withLock ShizukuReadyResult.Connected(recheck)
                }

                val deferred = CompletableDeferred<IGfxShellService?>()
                synchronized(pendingLock) {
                    pendingBindDeferred?.cancel()
                    pendingBindDeferred = deferred
                }

                try {
                    Shizuku.bindUserService(userServiceArgs, serviceConnection)
                } catch (e: SecurityException) {
                    clearPendingBind(deferred)
                    recordException("bindUserService", e)
                    val after = publishLiveState()
                    return@withLock if (!after.permissionGranted) {
                        ShizukuReadyResult.PermissionMissing
                    } else {
                        ShizukuReadyResult.BindFailed(lastExceptionMessage ?: "SecurityException")
                    }
                } catch (t: Throwable) {
                    clearPendingBind(deferred)
                    recordException("bindUserService", t)
                    publishLiveState()
                    return@withLock ShizukuReadyResult.BindFailed(
                        lastExceptionMessage ?: t.javaClass.simpleName
                    )
                }

                val bound = withTimeoutOrNull(timeoutMs) {
                    deferred.await()
                }
                clearPendingBind(deferred)

                if (bound != null && runCatching { bound.asBinder().pingBinder() }.getOrDefault(false)) {
                    lastExceptionMessage = null
                    publishLiveState()
                    return@withLock ShizukuReadyResult.Connected(bound)
                }

                val postState = publishLiveState()
                when {
                    !postState.installed -> ShizukuReadyResult.NotInstalled
                    !postState.binderAlive -> ShizukuReadyResult.BinderNotReceived
                    postState.preV11 -> ShizukuReadyResult.PreV11Unsupported
                    !postState.permissionGranted -> ShizukuReadyResult.PermissionMissing
                    else -> {
                        val reason = lastExceptionMessage
                            ?: "Timed out after ${timeoutMs}ms waiting for UserService"
                        lastExceptionMessage = reason
                        publishLiveState()
                        ShizukuReadyResult.BindFailed(reason)
                    }
                }
            }
        }

    suspend fun getServiceOrNull(): IGfxShellService? {
        return (awaitReady() as? ShizukuReadyResult.Connected)?.service
    }

    suspend fun execShell(command: String): Result<ShellExecResult> = withContext(Dispatchers.IO) {
        val bound = when (val ready = awaitReady()) {
            is ShizukuReadyResult.Connected -> ready.service
            ShizukuReadyResult.NotInstalled -> return@withContext Result.failure(ShizukuNotInstalledException())
            ShizukuReadyResult.BinderNotReceived -> return@withContext Result.failure(ShizukuBinderNotReceivedException())
            ShizukuReadyResult.PreV11Unsupported -> return@withContext Result.failure(ShizukuPreV11Exception())
            ShizukuReadyResult.PermissionMissing -> return@withContext Result.failure(ShizukuPermissionMissingException())
            is ShizukuReadyResult.BindFailed -> return@withContext Result.failure(ShizukuBindFailedException(ready.reason))
        }

        try {
            val bundle = bound.execCommand(command)
            val exitCode = bundle.getInt(GfxShellUserService.KEY_EXIT_CODE, -1)
            val stdout = bundle.getString(GfxShellUserService.KEY_STDOUT, "")
            val stderr = bundle.getString(GfxShellUserService.KEY_STDERR, "")
            Result.success(ShellExecResult(exitCode = exitCode, stdout = stdout, stderr = stderr))
        } catch (e: RemoteException) {
            recordException("execCommand", e)
            service = null
            publishLiveState()
            when (val rebound = awaitReady()) {
                is ShizukuReadyResult.Connected -> runCatching {
                    val bundle = rebound.service.execCommand(command)
                    ShellExecResult(
                        exitCode = bundle.getInt(GfxShellUserService.KEY_EXIT_CODE, -1),
                        stdout = bundle.getString(GfxShellUserService.KEY_STDOUT, ""),
                        stderr = bundle.getString(GfxShellUserService.KEY_STDERR, "")
                    )
                }.onFailure { err ->
                    recordException("execCommandRetry", err)
                    publishLiveState()
                }
                ShizukuReadyResult.NotInstalled -> Result.failure(ShizukuNotInstalledException())
                ShizukuReadyResult.BinderNotReceived -> Result.failure(ShizukuBinderNotReceivedException())
                ShizukuReadyResult.PreV11Unsupported -> Result.failure(ShizukuPreV11Exception())
                ShizukuReadyResult.PermissionMissing -> Result.failure(ShizukuPermissionMissingException())
                is ShizukuReadyResult.BindFailed -> Result.failure(ShizukuBindFailedException(rebound.reason))
            }
        } catch (e: SecurityException) {
            recordException("execCommand", e)
            publishLiveState()
            Result.failure(e)
        } catch (e: IOException) {
            recordException("execCommand", e)
            publishLiveState()
            Result.failure(e)
        } catch (t: Throwable) {
            recordException("execCommand", t)
            publishLiveState()
            Result.failure(t)
        }
    }

    suspend fun readTextFile(path: String): String? = withContext(Dispatchers.IO) {
        val bound = getServiceOrNull() ?: return@withContext null
        runCatching {
            bound.readFileText(path)
        }.onFailure {
            recordException("readFileText", it)
            if (it is RemoteException) {
                service = null
                publishLiveState()
            }
        }.getOrNull()
    }

    suspend fun listFilesRecursive(directory: String): List<String> = withContext(Dispatchers.IO) {
        val bound = getServiceOrNull() ?: return@withContext emptyList()
        runCatching {
            val bundle = bound.listFilesRecursive(directory)
            bundle.getStringArrayList(GfxShellUserService.KEY_PATHS)?.toList().orEmpty()
        }.onFailure {
            recordException("listFilesRecursive", it)
            if (it is RemoteException) {
                service = null
                publishLiveState()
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
                recordException("readFileBytesChunked", it)
                if (it is RemoteException) {
                    service = null
                    publishLiveState()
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
                recordException("writeFileBytesChunked", it)
                if (it is RemoteException) {
                    service = null
                    publishLiveState()
                }
            }.getOrDefault(false)
        }

    fun unbindIfNeeded() {
        runCatching {
            if (service != null) {
                Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
                service = null
                publishLiveState()
            }
        }
    }

    private fun completePendingBind(resolved: IGfxShellService?) {
        synchronized(pendingLock) {
            pendingBindDeferred?.complete(resolved)
            pendingBindDeferred = null
        }
    }

    private fun clearPendingBind(target: CompletableDeferred<IGfxShellService?>) {
        synchronized(pendingLock) {
            if (pendingBindDeferred === target) {
                pendingBindDeferred = null
            }
        }
    }

    private fun recordException(source: String, throwable: Throwable) {
        val msg = throwable.message?.takeIf { it.isNotBlank() } ?: throwable.javaClass.simpleName
        lastExceptionMessage = "$source: ${throwable.javaClass.simpleName}: $msg"
    }
}
