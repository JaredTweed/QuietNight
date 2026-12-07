package dev.jaredtweed.quietnight.sleep

import java.time.Instant
import java.time.ZoneId

/** Reuse a plan until its next boundary, a clock rollback, a zone change, or a schedule edit. */
internal class SleepPlanCache(
    private val calculate: (SleepConfig, Instant, ZoneId) -> SleepPlan = SleepSchedule::plan
) {
    private var config: SleepConfig? = null
    private var zone: ZoneId? = null
    private var calculatedAt: Instant? = null
    private var cached: SleepPlan? = null

    fun plan(config: SleepConfig, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): SleepPlan {
        val previous = cached
        val previousConfig = this.config
        if (previous != null && previousConfig != null && config.sameScheduleAs(previousConfig) && this.zone == zone &&
            calculatedAt?.let { now >= it } == true && (previous.nextChange == null || now < previous.nextChange)) return previous
        return calculate(config, now, zone).also {
            this.config = config
            this.zone = zone
            calculatedAt = now
            cached = it
        }
    }

    private fun SleepConfig.sameScheduleAs(other: SleepConfig): Boolean =
        mode == other.mode && when (mode) {
            ScheduleMode.ALWAYS -> true
            ScheduleMode.CUSTOM -> start == other.start && end == other.end
            ScheduleMode.SUN -> sunLocationSource == other.sunLocationSource &&
                (sunLocationSource == SunLocationSource.TIME_ZONE ||
                    (latitude == other.latitude && longitude == other.longitude))
        }
}
