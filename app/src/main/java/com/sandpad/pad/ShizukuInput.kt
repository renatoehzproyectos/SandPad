package com.sandpad.pad

import android.content.ComponentName
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import rikka.shizuku.Shizuku

/** App-side connection to the Shizuku process that injects the touches. */
object ShizukuInput {
    private var service: IInputService? = null
    private var started = false

    private val args = Shizuku.UserServiceArgs(
        ComponentName("com.sandpad.pad", InputService::class.java.name)
    ).daemon(false).processNameSuffix("input").version(1)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = if (binder != null && binder.pingBinder()) IInputService.Stub.asInterface(binder) else null
        }
        override fun onServiceDisconnected(name: ComponentName?) { service = null }
    }

    private val onBinder = Shizuku.OnBinderReceivedListener { bind() }
    private val onDead = Shizuku.OnBinderDeadListener { service = null }
    private val onPermission = Shizuku.OnRequestPermissionResultListener { _, result ->
        if (result == PackageManager.PERMISSION_GRANTED && started) bind()
    }

    private fun granted() = try {
        Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Exception) { false }

    private fun bind() {
        if (granted()) try { Shizuku.bindUserService(args, connection) } catch (_: Exception) {}
    }

    fun start() {
        if (started) return
        started = true
        Shizuku.addRequestPermissionResultListener(onPermission)
        Shizuku.addBinderDeadListener(onDead)
        Shizuku.addBinderReceivedListenerSticky(onBinder)
    }

    fun stop() {
        if (!started) return
        started = false
        Shizuku.removeRequestPermissionResultListener(onPermission)
        Shizuku.removeBinderDeadListener(onDead)
        Shizuku.removeBinderReceivedListener(onBinder)
        try { Shizuku.unbindUserService(args, connection, true) } catch (_: Exception) {}
        service = null
    }

    fun requestPermission(): String {
        if (!Shizuku.pingBinder()) return "Shizuku no está iniciado. Ábrelo e inícialo primero."
        if (granted()) { if (started) bind(); return "Shizuku ya está autorizado" }
        Shizuku.requestPermission(1)
        return "Acepta el permiso de Shizuku"
    }

    /** Returns false if Shizuku is not connected, so the caller can use the fallback. */
    fun gesture(xs: FloatArray, ys: FloatArray, times: LongArray): Boolean {
        val s = service ?: return false
        return try { s.gesture(xs, ys, times); true } catch (_: Exception) { false }
    }
}
