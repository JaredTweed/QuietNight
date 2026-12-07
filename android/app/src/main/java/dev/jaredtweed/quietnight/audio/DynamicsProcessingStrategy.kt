package dev.jaredtweed.quietnight.audio

import android.media.audiofx.DynamicsProcessing
import kotlin.math.abs

/** Flat, all-channel attenuation on the global output mix (API 28+). */
class DynamicsProcessingStrategy : AudioEffectStrategy {
    private val handle = AudioEffectHandle<DynamicsProcessing>("QuietNight:DynProc")

    override fun initialize(gainDb: Float): Boolean = handle.initialize({
        val config = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            2, // Stereo output mix.
            false, 0, false, 0, false, 0, false
        ).build().apply { setInputGainAllChannelsTo(gainDb) }
        DynamicsProcessing(AudioEffectStrategy.EFFECT_PRIORITY, AudioEffectStrategy.GLOBAL_SESSION_ID, config)
    }, { applyGain(it, gainDb) })

    // DynamicsProcessing exposes input gain rather than a global output-gain setter.
    override fun setAttenuation(dB: Float): Boolean =
        handle.apply { applyGain(it, dB) }

    private fun applyGain(effect: DynamicsProcessing, gainDb: Float) {
        val channels = effect.channelCount
        check(channels > 0) { "Effect reported no channels" }
        effect.setInputGainAllChannelsTo(gainDb)
        for (channel in 0 until channels) {
            check(abs(effect.getInputGainByChannelIndex(channel) - gainDb) <= .1f) {
                "Input gain was not applied to channel $channel"
            }
        }
    }

    override fun release() = handle.release()
}
