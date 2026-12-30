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
private var cachedBitmapDimPaint: Paint? = null

/**
 * Applies a hardware-accelerated ColorMatrix scale to ExoPlayer's SubtitleView only while
 * bitmap subtitles (PGS/DVB/VobSub) are on screen during HDR/DV playback. Text cues are already
 * dimmed through their style colors, so the layer stays disabled (LAYER_TYPE_NONE) for text.
 */
private fun PlayerRuntimeController.applyBitmapSubtitleDimming(cues: List<Cue>) {
    val view = exoSubtitleViewRef?.get() ?: return
    val state = _uiState.value
    val hasBitmapCue = cues.any { it.bitmap != null }
    val hasTextCue = cues.any { it.bitmap == null && !it.text.isNullOrEmpty() }
    val shouldDimBitmap = state.isHdrVideo && state.subtitleStyle.hdrStyleEnabled && hasBitmapCue
    if (!shouldDimBitmap) {
        // Keep the existing hardware layer across empty gaps between PGS lines to avoid thrashing
        // GPU layer creation/destruction; tear it down immediately when text cues or SDR arrive.
        if (cues.isEmpty() && lastBitmapDimFactor < 0.999f && state.isHdrVideo && state.subtitleStyle.hdrStyleEnabled) {
            return
        }
        if (hasTextCue || !state.isHdrVideo || !state.subtitleStyle.hdrStyleEnabled || lastBitmapDimFactor < 0.999f) {
            if (view.layerType != View.LAYER_TYPE_NONE) {
                view.setLayerType(View.LAYER_TYPE_NONE, null)
            }
            lastBitmapDimFactor = 1f
        }
        return
    }
    val factor = state.subtitleStyle.forVideo(true).fileColorBrightness.coerceIn(0.1f, 1f)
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
    val paint = cachedBitmapDimPaint ?: Paint().also { cachedBitmapDimPaint = it }
    paint.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setScale(factor, factor, factor, 1f) })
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
