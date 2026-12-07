package dev.jaredtweed.quietnight.audio

import android.content.Context
import android.util.Log
import dev.jaredtweed.quietnight.util.Prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Serializes native-effect ownership, requested gain, and persisted audio state. */
class AudioController internal constructor(
    context: Context,
    private val strategyFactories: List<() -> AudioEffectStrategy>
) {
    constructor(context: Context) : this(context, listOf(::DynamicsProcessingStrategy, ::LoudnessEnhancerStrategy))

    private val context = context.applicationContext
    private val tag = "QuietNight:AudioCtrl"
    @Volatile private var strategy: AudioEffectStrategy? = null
    private var strategyIndex = -1
    private var released = false
    val lockedFloorDb = 0f

    /** Optional policy hook retained for callers; Quiet Night always uses the open default. */
    var proProvider: () -> Boolean = { true }
    fun keepsLevel(): Boolean = proProvider()

    private val _attenuationDb = MutableStateFlow(Prefs.getAttenuation(this.context))
    val attenuationDb: StateFlow<Float> = _attenuationDb.asStateFlow()

    val isEffectAvailable: Boolean get() = strategy != null
    var onEffectState: ((available: Boolean, preferred: Boolean) -> Unit)? = null
    val usingPreferredStrategy: Boolean
        get() = strategy is DynamicsProcessingStrategy

    /** Idempotent initialization. A failed candidate is released before trying the fallback. */
    @Synchronized
    fun initialize(): Boolean {
        if (released) return false
        if (isEffectAvailable) return true
        val keepLevel = proProvider()
        val gain = if (keepLevel) _attenuationDb.value else _attenuationDb.value.coerceAtLeast(lockedFloorDb)
        attach(gain)
        if (isEffectAvailable) remember(gain, keepLevel)
        onEffectState?.invoke(isEffectAvailable, usingPreferredStrategy)
        return isEffectAvailable
    }

    private fun attach(gain: Float, startIndex: Int = 0): Boolean {
        for (index in startIndex until strategyFactories.size) {
            var candidate: AudioEffectStrategy? = null
            val initialized = try {
                candidate = strategyFactories[index]()
                candidate.initialize(gain)
            } catch (failure: RuntimeException) {
                Log.w(tag, "Audio effect initialization failed", failure)
                false
            }
            if (initialized) {
                strategy = candidate
                strategyIndex = index
                return true
            }
            candidate?.let { releaseSafely(it) }
        }
        return false
    }

    enum class GainSource { QUIET_STEP, CURVE_REMAINDER, SYSTEM, MUTE }

    /** Invalid requests and calls after release cannot alter the effect or saved level. */
    @Synchronized
    fun setAttenuation(dB: Float, source: GainSource = GainSource.SYSTEM): Boolean {
        if (released || !dB.isFinite()) return false
        val requested = dB.coerceIn(Prefs.ATTENUATION_MIN, Prefs.ATTENUATION_MAX)
        val keepLevel = proProvider()
        val clamped = if (keepLevel) requested else requested.coerceAtLeast(lockedFloorDb)
        val current = strategy
        val wasPreferred = usingPreferredStrategy
        val applied = if (current == null) attach(clamped) else {
            val accepted = try { current.setAttenuation(clamped) }
            catch (failure: RuntimeException) {
                Log.w(tag, "Audio effect update failed", failure)
                false
            }
            if (accepted) true else {
                val fallbackIndex = strategyIndex + 1
                releaseStrategy()
                attach(clamped, fallbackIndex)
            }
        }
        // Keep the desired gain when the audio server fails so reattach can restore it.
        remember(clamped, keepLevel)
        if ((current != null) != applied || wasPreferred != usingPreferredStrategy)
            onEffectState?.invoke(applied, usingPreferredStrategy)
        Log.d(tag, "Requested gain ${clamped}dB (source=$source, applied=$applied)")
        return applied
    }

    fun mute() = setAttenuation(Prefs.ATTENUATION_MIN, GainSource.MUTE)
    fun passThrough() = setAttenuation(Prefs.ATTENUATION_MAX)

    /** Rebuild after routing or audio-mode changes, preserving the desired gain. */
    @Synchronized
    fun reattach() {
        if (released) return
        releaseStrategy()
        initialize()
    }

    /** Idempotent, terminal teardown; late callbacks cannot recreate an effect. */
    @Synchronized
    fun release() {
        if (released) return
        released = true
        releaseStrategy()
        onEffectState = null
    }

    private fun releaseStrategy() {
        val current = strategy
        strategy = null
        strategyIndex = -1
        current?.let { releaseSafely(it) }
    }

    private fun remember(gain: Float, keepLevel: Boolean) {
        _attenuationDb.value = gain
        if (keepLevel) Prefs.setAttenuation(context, gain)
    }

    private fun releaseSafely(effect: AudioEffectStrategy) {
        try { effect.release() }
        catch (failure: RuntimeException) { Log.w(tag, "Audio effect release failed", failure) }
    }
}
