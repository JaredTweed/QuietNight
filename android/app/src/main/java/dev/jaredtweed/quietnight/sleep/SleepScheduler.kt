package dev.jaredtweed.quietnight.sleep

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.*
import android.os.Build
import dev.jaredtweed.quietnight.service.VolumeControlService
import dev.jaredtweed.quietnight.util.PermissionHelper

object SleepScheduler {
    private val schedule = SleepPlanCache()

    private fun alarm(context: Context) = PendingIntent.getBroadcast(context, 802,
        Intent(context, ScheduleReceiver::class.java).setAction("quietnight.SCHEDULE"),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun hasTimingPermission(context: Context): Boolean = Build.VERSION.SDK_INT < 31 ||
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()

    fun anyEnabled(config: SleepConfig): Boolean = config.screen || config.audio

    /**
     * Screen uses either the connected accessibility overlay or application-overlay access.
     * Audio never waits for screen access.
     */
    fun screenReady(context: Context, config: SleepConfig): Boolean = !config.screen ||
        (ScreenOverlayService.isConnected() || PermissionHelper.canDrawOverlays(context))

    fun timingReady(context: Context, config: SleepConfig): Boolean =
        config.mode == ScheduleMode.ALWAYS || ScreenOverlayService.hasLiveSchedule() || hasTimingPermission(context)

    fun screenRunnable(context: Context, config: SleepConfig): Boolean =
        config.screen && screenReady(context, config) && timingReady(context, config)

    fun audioRunnable(context: Context, config: SleepConfig): Boolean =
        config.audio

    fun ready(context: Context, config: SleepConfig = SleepSettings.read(context)): Boolean =
        anyEnabled(config) && screenReady(context, config) && timingReady(context, config)

    fun reconcile(context: Context, refreshNotification: Boolean = false) {
        val config = SleepSettings.read(context)
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = alarm(context)
        val plan = if (config.screen) schedule.plan(config) else null
        val live = if (config.screen && screenReady(context, config) && ScreenOverlayService.hasLiveSchedule()) {
            ScreenOverlayService.armSchedule(plan?.nextChange)
        } else {
            ScreenOverlayService.cancelSchedule()
            false
        }
        val screenOn = screenRunnable(context, config)
        val screenActive = screenOn && plan?.active == true
        val audioOn = audioRunnable(context, config)
        val boundary = plan?.nextChange
        val exactScheduled = if (screenOn && !live && boundary != null) {
            try {
                // The same PendingIntent replaces any previous alarm.
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, boundary.toEpochMilli(), pi)
                true
            } catch (_: SecurityException) {
                false
            }
        } else false
        if (!exactScheduled) manager.cancel(pi)
        // Apply trusted filtering immediately on wake; service startup is asynchronous.
        ScreenOverlayService.update(config.copy(screen = screenActive), plan)
        if (screenActive || audioOn) {
            try {
                val intent = Intent(context, VolumeControlService::class.java)
                if (refreshNotification) intent.action = VolumeControlService.ACTION_REFRESH_NOTIFICATION
                context.startForegroundService(intent)
            }
            catch (_: IllegalStateException) { /* Android refused background start; next foreground open retries. */ }
            catch (_: SecurityException) { /* Permission may have just been revoked. */ }
        } else {
            context.stopService(Intent(context, VolumeControlService::class.java))
        }
    }
}

class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { SleepScheduler.reconcile(context) }
}
