package org.forestnav.app

import android.app.Instrumentation
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent

/**
 * Plays touch gestures on a connected device, for checking the map by hand from a computer: `adb shell input`
 * cannot make a two-finger gesture, and SELinux refuses raw writes to the touch screen.
 *
 *     adb shell am instrument -w -e steps "start;wait:3000;tap:93,192;wait:15000;pinch:300,1000,420,1000,150,1000,570,1000,30;wait:20000" \
 *         org.forestnav.app.test/org.forestnav.app.GestureDriver
 *
 * Steps, separated by `;`: `start` (open the map screen), `wait:ms`, `tap:x,y`, `drag:x0,y0,x1,y1,frames`,
 * `pinch:a0x,a0y,a1x,a1y,b0x,b0y,b1x,b1y,frames` (two fingers from the a points to the b points). Screen pixels.
 * The app is restarted by `am instrument`, so a run starts with `start`; the last `wait` leaves time to take
 * screenshots before the run ends and the process is closed.
 */
class GestureDriver : Instrumentation() {

    private var steps = ""

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        steps = arguments?.getString("steps").orEmpty()
        start()
    }

    override fun onStart() {
        super.onStart()
        val out = Bundle()
        try {
            for (raw in steps.split(';').map { it.trim() }.filter { it.isNotEmpty() }) {
                val name = raw.substringBefore(':')
                val n = raw.substringAfter(':', "").split(',').filter { it.isNotBlank() }.map { it.trim().toFloat() }
                when (name) {
                    "start" -> startActivitySync(
                        Intent(Intent.ACTION_MAIN).setClassName(targetContext.packageName, "org.forestnav.app.MapActivity")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                    "wait" -> SystemClock.sleep(n[0].toLong())
                    "tap" -> drag(n[0], n[1], n[0], n[1], 1)
                    "drag" -> drag(n[0], n[1], n[2], n[3], n[4].toInt())
                    "pinch" -> pinch(n[0], n[1], n[2], n[3], n[4], n[5], n[6], n[7], n[8].toInt())
                    else -> throw IllegalArgumentException("unknown step $raw")
                }
                out.putString("done_$name", raw)
            }
            finish(0, out)
        } catch (t: Throwable) {
            out.putString("error", t.toString())
            finish(1, out)
        }
    }

    private fun inject(e: MotionEvent) {
        e.source = InputDevice.SOURCE_TOUCHSCREEN
        uiAutomation.injectInputEvent(e, true)
        e.recycle()
    }

    private fun drag(x0: Float, y0: Float, x1: Float, y1: Float, frames: Int) {
        val down = SystemClock.uptimeMillis()
        inject(MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, x0, y0, 0))
        for (i in 1..frames) {
            val t = i / frames.toFloat()
            SystemClock.sleep(16)
            inject(MotionEvent.obtain(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE, x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, 0))
        }
        inject(MotionEvent.obtain(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, x1, y1, 0))
    }

    private fun pinch(
        a0x: Float, a0y: Float, a1x: Float, a1y: Float,
        b0x: Float, b0y: Float, b1x: Float, b1y: Float,
        frames: Int,
    ) {
        val props = Array(2) { i -> MotionEvent.PointerProperties().apply { id = i; toolType = MotionEvent.TOOL_TYPE_FINGER } }
        val coords = Array(2) { MotionEvent.PointerCoords().apply { pressure = 1f; size = 1f } }
        fun at(x0: Float, y0: Float, x1: Float, y1: Float) {
            coords[0].x = x0; coords[0].y = y0; coords[1].x = x1; coords[1].y = y1
        }
        fun ev(down: Long, action: Int, count: Int) =
            MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, count, props, coords, 0, 0, 1f, 1f, 0, 0,
                InputDevice.SOURCE_TOUCHSCREEN, 0)

        val down = SystemClock.uptimeMillis()
        at(a0x, a0y, a1x, a1y)
        inject(ev(down, MotionEvent.ACTION_DOWN, 1))
        SystemClock.sleep(16)
        inject(ev(down, MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 2))
        for (i in 1..frames) {
            val t = i / frames.toFloat()
            SystemClock.sleep(16)
            at(a0x + (b0x - a0x) * t, a0y + (b0y - a0y) * t, a1x + (b1x - a1x) * t, a1y + (b1y - a1y) * t)
            inject(ev(down, MotionEvent.ACTION_MOVE, 2))
        }
        SystemClock.sleep(16)
        inject(ev(down, MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 2))
        inject(ev(down, MotionEvent.ACTION_UP, 1))
    }
}
