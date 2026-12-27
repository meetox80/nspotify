package android.os

import javax.swing.SwingUtilities
import javax.swing.Timer

object SystemClock {
    fun elapsedRealtime(): Long = System.nanoTime() / 1_000_000
}

object Looper {
    fun getMainLooper(): Looper = this
}

class Handler(looper: Looper) {
    private val timers = mutableMapOf<Runnable, Timer>()

    fun post(task: Runnable) = SwingUtilities.invokeLater(task)

    fun postDelayed(task: Runnable, delay: Long) {
        removeCallbacks(task)
        val timer = Timer(delay.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()) {
            timers.remove(task)
            task.run()
        }
        timer.isRepeats = false
        timers[task] = timer
        timer.start()
    }

    fun removeCallbacks(task: Runnable) {
        timers.remove(task)?.stop()
    }
}

object Build {
    object VERSION {
        const val SDK_INT = 31
    }
}
