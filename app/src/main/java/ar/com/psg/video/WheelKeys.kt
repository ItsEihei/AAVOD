package ar.com.psg.video

internal enum class Wheel { NEXT, PREVIOUS, FORWARD, BACK }

internal class WheelKeys(private val schedule: (Long) -> Unit, private val cancel: () -> Unit, private val act: (Wheel) -> Unit) {
    private var pressed: Int? = null
    private var holding = false
    private var quiet = 0L
    private var downOnly = false

    fun key(down: Boolean, code: Int, repeat: Int, longPress: Boolean): Boolean {
        when (code) {
            android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> if (down && repeat == 0) act(Wheel.FORWARD)
            android.view.KeyEvent.KEYCODE_MEDIA_REWIND -> if (down && repeat == 0) act(Wheel.BACK)
            android.view.KeyEvent.KEYCODE_MEDIA_NEXT, android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS -> wheel(down, code, repeat > 0 || longPress)
            else -> return false
        }
        return true
    }

    private fun wheel(down: Boolean, code: Int, repeated: Boolean) {
        when {
            !down -> if (code == pressed) {
                val tap = !holding
                release()
                if (tap) act(skip(code))
            }
            repeated -> if (code == pressed) {
                if (holding) quiet = 0 else { cancel(); hold() }
            } else if (pressed == null && !downOnly) {
                pressed = code
                hold()
            }
            downOnly || pressed != null -> {
                downOnly = true
                release()
                act(skip(code))
            }
            else -> {
                pressed = code
                schedule(HOLD_MS)
            }
        }
    }

    fun tick() {
        if (pressed == null) return
        if (!holding) return hold()
        quiet += HOLD_MS
        if (quiet >= HOLD_STALE_MS) return
        seek()
    }

    private fun hold() {
        holding = true
        quiet = 0
        seek()
    }

    private fun seek() {
        act(if (pressed == android.view.KeyEvent.KEYCODE_MEDIA_NEXT) Wheel.FORWARD else Wheel.BACK)
        schedule(HOLD_MS)
    }

    private fun release() {
        cancel()
        pressed = null
        holding = false
    }

    private fun skip(code: Int) = if (code == android.view.KeyEvent.KEYCODE_MEDIA_NEXT) Wheel.NEXT else Wheel.PREVIOUS

    private companion object {
        const val HOLD_MS = 500L
        const val HOLD_STALE_MS = 3000L
    }
}
