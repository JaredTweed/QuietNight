package dev.jaredtweed.quietnight.sleep

import android.app.AlarmManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.time.Instant

/** A component-owned timer, used only while Android keeps the accessibility service bound. */
internal class LiveScreenSchedule(context: Context, private val changed: () -> Unit) {
    private val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val handler = Handler(Looper.getMainLooper())
    private var pending: BoundaryAlarm? = null
    private var closed = false
    private var failed = false
    private inner class BoundaryAlarm(val at: Instant) : AlarmManager.OnAlarmListener {
        override fun onAlarm() {
            // Android can already have queued delivery when we replace or cancel an alarm.
            if (pending !== this) return
            pending = null
            // Recalculate from the wall clock, including early delivery after a clock rollback.
            changed()
        }
    }

    // Android 12/13 required exact-alarm access even for listener alarms. Android 14+
    // explicitly exempts this overload, but cancels it when its owning component stops.
    val available: Boolean get() = !closed && !failed &&
        (Build.VERSION.SDK_INT < 31 || Build.VERSION.SDK_INT >= 34)

    fun arm(boundary: Instant?): Boolean {
        if (!available) return false
        if (pending?.at == boundary) return true
        cancel()
        if (boundary == null) return true
        val alarm = BoundaryAlarm(boundary)
        return try {
            manager.setExact(AlarmManager.RTC_WAKEUP, boundary.toEpochMilli(),
                "Quiet Night screen schedule", alarm, handler)
            pending = alarm
            true
        } catch (_: SecurityException) {
            failed = true
            false
        }
    }

    fun cancel() {
        val alarm = pending ?: return
        pending = null
        manager.cancel(alarm)
        // Let AlarmManager's queued wrapper finish so it can acknowledge delivery and
        // release its wake lock. The listener above makes stale delivery harmless.
    }

    fun close() { closed = true; cancel() }
}
