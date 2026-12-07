package dev.jaredtweed.quietnight.audio

import android.media.audiofx.LoudnessEnhancer
import kotlin.math.roundToInt

/** Best-effort fallback; support for negative millibel gain depends on the device. */
class LoudnessEnhancerStrategy : AudioEffectStrategy {
    private val handle = AudioEffectHandle<LoudnessEnhancer>("QuietNight:LE")

    override fun initialize(gainDb: Float): Boolean = handle.initialize(
        { LoudnessEnhancer(AudioEffectStrategy.GLOBAL_SESSION_ID) },
        { applyGain(it, gainDb) }
    )

    override fun setAttenuation(dB: Float): Boolean =
        handle.apply { applyGain(it, dB) }

    private fun applyGain(effect: LoudnessEnhancer, gainDb: Float) {
        val millibels = (gainDb * MILLIBELS_PER_DB).roundToInt()
        effect.setTargetGain(millibels)
        check(effect.targetGain == millibels.toFloat()) { "Target gain was not applied" }
    }

    override fun release() = handle.release()

    private companion object { const val MILLIBELS_PER_DB = 100 }
}
