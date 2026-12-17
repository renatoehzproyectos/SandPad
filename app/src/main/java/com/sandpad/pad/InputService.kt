package com.sandpad.pad

import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
import kotlin.random.Random
import kotlin.system.exitProcess

/** Runs inside Shizuku (shell or root) and injects touchscreen events that look like a finger. */
class InputService : IInputService.Stub() {
    private val manager: Any
    private val inject: java.lang.reflect.Method

    init {
        // Android 14+ moved injection to InputManagerGlobal
        val cls = try { Class.forName("android.hardware.input.InputManagerGlobal") }
        catch (_: ClassNotFoundException) { Class.forName("android.hardware.input.InputManager") }
        manager = cls.getDeclaredMethod("getInstance").invoke(null)!!
        inject = cls.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
    }

    override fun destroy() { exitProcess(0) }

    /** Id of the real touchscreen, so the events carry the same device as your finger. */
    private fun touchDevice(): Int = InputDevice.getDeviceIds().firstOrNull { id ->
        val d = InputDevice.getDevice(id)
        d != null && !d.isVirtual && d.supportsSource(InputDevice.SOURCE_TOUCHSCREEN)
    } ?: 0

    private fun send(down: Long, action: Int, x: Float, y: Float, device: Int) {
        val props = MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_FINGER }
        val c = MotionEvent.PointerCoords().apply {
            this.x = x; this.y = y
            pressure = if (action == MotionEvent.ACTION_UP) 0f else 0.55f + Random.nextFloat() * 0.15f
            size = 0.04f + Random.nextFloat() * 0.01f
            touchMajor = 24f + Random.nextFloat() * 4f; touchMinor = touchMajor * 0.85f
            toolMajor = touchMajor; toolMinor = touchMinor
        }
        val e = MotionEvent.obtain(
            down, SystemClock.uptimeMillis(), action, 1, arrayOf(props), arrayOf(c),
            0, 0, 1f, 1f, device, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
        )
        try { inject.invoke(manager, e, if (action == MotionEvent.ACTION_MOVE) 0 else 2) }
        finally { e.recycle() }
    }

    @Synchronized
    override fun gesture(xs: FloatArray, ys: FloatArray, times: LongArray) {
        if (xs.isEmpty() || xs.size != ys.size || xs.size != times.size) return
        val device = touchDevice()
        val down = SystemClock.uptimeMillis()
        var x = xs[0]
        var y = ys[0]
        send(down, MotionEvent.ACTION_DOWN, x, y, device)
        try {
            var i = 1
            while (true) {
                val t = SystemClock.uptimeMillis() - down
                while (i < times.size && times[i] <= t) i++
                if (i >= times.size) break
                val f = (t - times[i - 1]).toFloat() / (times[i] - times[i - 1]).coerceAtLeast(1L)
                val nx = xs[i - 1] + (xs[i] - xs[i - 1]) * f
                val ny = ys[i - 1] + (ys[i] - ys[i - 1]) * f
                if (nx != x || ny != y) { x = nx; y = ny; send(down, MotionEvent.ACTION_MOVE, x, y, device) }
                SystemClock.sleep(8)
            }
            x = xs.last(); y = ys.last()
            send(down, MotionEvent.ACTION_MOVE, x, y, device)
        } finally {
            send(down, MotionEvent.ACTION_UP, x, y, device)
        }
    }
}
