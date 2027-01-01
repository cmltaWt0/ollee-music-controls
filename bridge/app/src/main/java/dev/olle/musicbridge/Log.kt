package dev.olle.musicbridge

import android.os.Handler
import android.os.Looper
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** Recent events, shown in MainActivity and in logcat. */
object Log {
    private val main = Handler(Looper.getMainLooper())
    private val lines = ArrayDeque<String>()
    var onChange: (() -> Unit)? = null

    fun add(message: String) {
        android.util.Log.i("OlleBridge", message)
        main.post {
            lines.addFirst("${LocalTime.now().truncatedTo(ChronoUnit.SECONDS)}  $message")
            while (lines.size > 100) lines.removeLast()
            onChange?.invoke()
        }
    }

    fun text() = lines.joinToString("\n")
}
