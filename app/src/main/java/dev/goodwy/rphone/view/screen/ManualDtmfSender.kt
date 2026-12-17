package dev.goodwy.rphone.view.screen

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** All operations run on the main looper. One queue belongs to one visible call. */
internal class ManualDtmfSender(
    private val active: () -> Boolean,
    private val play: (Char) -> Unit,
    private val stop: () -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val pending = ArrayDeque<Char>()
    private var playing = false
    var busy by mutableStateOf(false)
        private set

    fun send(key: Char): Boolean {
        if (!active()) { cancel(); return false }
        if (key !in "0123456789*#") return false
        pending.addLast(key)
        if (!busy) next()
        return busy
    }

    private fun next() {
        if (pending.isEmpty() || !active()) { cancel(); return }
        busy = true
        try {
            play(pending.removeFirst())
            playing = true
            handler.postDelayed({
                stopTone()
                handler.postDelayed(::next, 100L)
            }, 150L)
        } catch (failure: RuntimeException) {
            android.util.Log.w("ManualDtmf", "Start failed: " + failure.javaClass.simpleName)
            cancel()
        }
    }

    private fun stopTone() {
        if (!playing) return
        playing = false
        try {
            stop()
        } catch (failure: RuntimeException) {
            android.util.Log.w("ManualDtmf", "Stop failed: " + failure.javaClass.simpleName)
            pending.clear()
        }
    }

    fun cancel() {
        handler.removeCallbacksAndMessages(null)
        pending.clear()
        busy = false
        stopTone()
    }
}
