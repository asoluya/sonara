package com.sonara.app.auramix

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AuraMixConfig(
    val enabled: Boolean = false,
    val mode: AuraMixMode = AuraMixMode.SMART,
    val durationMs: Long = 600L,
    val autoCalculate: Boolean = true,
)

data class AuraMixVisualTransition(
    val fromArtwork: String,
    val fromTitle: String,
    val fromArtist: String,
    val toArtwork: String,
    val toTitle: String,
    val toArtist: String,
    val progress: Float,
)

class AuraMixSettings(context: Context) {
    // Frozen at defaults (the audio settings page was removed): in-memory only.
    private val mutable = MutableStateFlow(AuraMixConfig())
    val state = mutable.asStateFlow()
    private val visualMutable = MutableStateFlow<AuraMixVisualTransition?>(null)
    val visual = visualMutable.asStateFlow()

    fun update(change: (AuraMixConfig) -> AuraMixConfig) {
        val changed = change(mutable.value)
        mutable.value = changed.copy(durationMs = changed.durationMs.coerceIn(120, 12_000))
    }

    fun publishVisual(value: AuraMixVisualTransition?) { visualMutable.value = value }
}
