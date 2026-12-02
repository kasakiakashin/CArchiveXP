package com.local.carchivexp.data.shizuku

import android.content.ComponentName
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import com.local.carchivexp.BuildConfig
import com.local.carchivexp.IPrivilegedFileService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku

enum class ShizukuState { NOT_INSTALLED, NO_PERMISSION, CONNECTING, READY }

/**
 * Ponte entre o app e o Shizuku: acompanha o binder e a permissão e mantém o
 * [IPrivilegedFileService] vinculado, com reconexão automática.
 */
object ShizukuBridge {
    private const val TAG = "ShizukuBridge"
    private const val REQUEST_CODE = 4210

    private val _state = MutableStateFlow(ShizukuState.NOT_INSTALLED)
    val state: StateFlow<ShizukuState> = _state.asStateFlow()

    @Volatile
    var service: IPrivilegedFileService? = null
        private set

    private val mainHandler = Handler(Looper.getMainLooper())
    private var initialized = false
    private var bound = false
    private var reconnectAttempts = 0
    private lateinit var packageName: String

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(ComponentName(packageName, PrivilegedFileService::class.java.name))
            .daemon(false)
            .processNameSuffix("file_service")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder != null && binder.pingBinder()) {
                service = IPrivilegedFileService.Stub.asInterface(binder)
                reconnectAttempts = 0
                _state.value = ShizukuState.READY
            } else {
                onServiceLost()
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) = onServiceLost()
    }

    private val binderReceived = Shizuku.OnBinderReceivedListener { refresh() }

    private val binderDead = Shizuku.OnBinderDeadListener {
        service = null
        bound = false
        _state.value = ShizukuState.NOT_INSTALLED
    }

    private val permissionResult = Shizuku.OnRequestPermissionResultListener { code, result ->
        if (code == REQUEST_CODE) {
            if (result == PackageManager.PERMISSION_GRANTED) bindService()
            else _state.value = ShizukuState.NO_PERMISSION
        }
    }

    fun init(packageName: String) {
        if (initialized) return
        initialized = true
        this.packageName = packageName
        Shizuku.addBinderReceivedListenerSticky(binderReceived)
        Shizuku.addBinderDeadListener(binderDead)
        Shizuku.addRequestPermissionResultListener(permissionResult)
    }

    private fun isBinderAlive(): Boolean = try {
        Shizuku.pingBinder()
    } catch (_: Throwable) {
        false
    }

    private fun hasPermission(): Boolean = try {
        !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
        false
    }

    private fun serviceAlive(): Boolean = try {
        service?.asBinder()?.pingBinder() == true
    } catch (_: Throwable) {
        false
    }

    /** Reavalia o estado e (re)conecta o serviço quando possível. */
    fun refresh() {
        when {
            !isBinderAlive() -> {
                service = null
                _state.value = ShizukuState.NOT_INSTALLED
            }
            !hasPermission() -> _state.value = ShizukuState.NO_PERMISSION
            serviceAlive() -> _state.value = ShizukuState.READY
            else -> bindService()
        }
    }

    /** Ação de 1 toque do indicador: pede permissão ou força reconexão. */
    fun requestOrReconnect() {
        if (!isBinderAlive()) {
            _state.value = ShizukuState.NOT_INSTALLED
            return
        }
        if (!hasPermission()) {
            try {
                Shizuku.requestPermission(REQUEST_CODE)
            } catch (t: Throwable) {
                Log.w(TAG, "requestPermission falhou", t)
            }
            return
        }
        if (bound) {
            try {
                Shizuku.unbindUserService(userServiceArgs, connection, true)
            } catch (_: Throwable) {
            }
            bound = false
            service = null
        }
        bindService()
    }

    private fun bindService() {
        if (serviceAlive()) {
            _state.value = ShizukuState.READY
            return
        }
        _state.value = ShizukuState.CONNECTING
        try {
            Shizuku.bindUserService(userServiceArgs, connection)
            bound = true
        } catch (t: Throwable) {
            Log.e(TAG, "bindUserService falhou", t)
            _state.value = ShizukuState.NO_PERMISSION
        }
    }

    private fun onServiceLost() {
        service = null
        bound = false
        if (isBinderAlive() && hasPermission() && reconnectAttempts < 5) {
            reconnectAttempts++
            _state.value = ShizukuState.CONNECTING
            // Reconexão automática com backoff curto para o processo remoto reiniciar.
            mainHandler.postDelayed({ bindService() }, 500L * reconnectAttempts)
        } else {
            refresh()
        }
    }

    fun requireService(): IPrivilegedFileService =
        service ?: throw IllegalStateException("Shizuku não conectado. Toque no indicador Shizuku.")
}
