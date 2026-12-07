package dev.jaredtweed.quietnight.audio

/**
 * Abstraction over different AudioEffect implementations.
 * Allows runtime strategy selection based on device capability.
 */
interface AudioEffectStrategy {
    /** Configure the requested gain before enabling the effect. */
    fun initialize(gainDb: Float): Boolean

    /**
     * Sets the attenuation level. Returns true when the effect reports the requested gain.
     * @param dB value in decibels, range [ATTENUATION_MIN, 0.0]
     *            0.0 = no attenuation (pass-through)
     *            -30.0 = near-silent
     */
    fun setAttenuation(dB: Float): Boolean

    /** Release all audio resources. Must be called on Service destroy. */
    fun release()

    companion object {
        const val GLOBAL_SESSION_ID = 0
        const val EFFECT_PRIORITY   = 0
    }
}
