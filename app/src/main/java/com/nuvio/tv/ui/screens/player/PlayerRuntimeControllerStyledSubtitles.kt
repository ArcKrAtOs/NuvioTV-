package com.nuvio.tv.ui.screens.player

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.view.View
import androidx.media3.common.text.Cue

internal fun PlayerRuntimeController.presentExoCues(cues: List<Cue>): List<Cue> {
    val routed = styledSubtitles.present(cues, canStyleExoSubtitles())
    applyBitmapSubtitleDimming(routed)
    return routed
}

internal fun PlayerRuntimeController.refreshStyledSubtitles() {
    if (isUsingMpvEngine()) {
        syncMpvStyledSubtitles()
        return
    }
    val routed = styledSubtitles.refresh(canStyleExoSubtitles())
    exoSubtitleViewRef?.get()?.setCues(routed)
    applyBitmapSubtitleDimming(routed)
}

private var lastBitmapDimFactor: Float = 1f

/**
 * Applies a hardware-accelerated ColorMatrix scale to ExoPlayer's SubtitleView only while
 * bitmap subtitles (PGS/DVB/VobSub) are on screen during HDR/DV playback. Text cues are already
 * dimmed through their style colors, so the layer stays disabled (LAYER_TYPE_NONE) for text.
 */
private fun PlayerRuntimeController.applyBitmapSubtitleDimming(cues: List<Cue>) {
    val view = exoSubtitleViewRef?.get() ?: return
    val state = _uiState.value
    val factor = if (state.isHdrVideo && state.subtitleStyle.hdrStyleEnabled && cues.any { it.bitmap != null }) {
        state.subtitleStyle.forVideo(true).fileColorBrightness.coerceIn(0.1f, 1f)
    } else {
        1f
    }
    if (factor >= 0.999f) {
        if (lastBitmapDimFactor < 0.999f || view.layerType != View.LAYER_TYPE_NONE) {
            lastBitmapDimFactor = 1f
            view.setLayerType(View.LAYER_TYPE_NONE, null)
        }
        return
    }
    if (kotlin.math.abs(lastBitmapDimFactor - factor) < 0.005f && view.layerType == View.LAYER_TYPE_HARDWARE) {
        return
    }
    lastBitmapDimFactor = factor
    val matrix = ColorMatrix().apply { setScale(factor, factor, factor, 1f) }
    val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) }
    view.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
}

internal fun PlayerRuntimeController.syncMpvStyledSubtitles() {
    val view = mpvView ?: return
    styledSubtitles.showMpvText(view.syncStyledSubtitles(_uiState.value.subtitleStyle.usesStyledRenderer))
}

private fun PlayerRuntimeController.canStyleExoSubtitles(): Boolean =
    _uiState.value.subtitleStyle.usesStyledRenderer &&
        !PlayerSubtitleUtils.isAssOrSsaSelected(
            tracks = _exoPlayer?.currentTracks,
            sidecarKey = activeSidecarSubtitleKey,
            hasExternalLibassTrack = activeLibassExternalSubtitleKey != null
        )
