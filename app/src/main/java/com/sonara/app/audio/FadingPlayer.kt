package com.sonara.app.audio

import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi

/**
 * Transport-command wrapper around the player (UI, notification and headset
 * commands all pass through it via the media session). The fade option was
 * removed with the audio settings page, so play/pause apply immediately (the
 * old default). seekToPrevious keeps the pinned native behavior.
 */
@UnstableApi
class FadingPlayer(private val delegate: Player) : ForwardingPlayer(delegate) {
    private var requested = delegate.playWhenReady
    val isPlayRequested: Boolean get() = requested
    init {
        delegate.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady) requested = false
            }
        })
    }
    override fun play() = setPlayWhenReady(true)
    override fun pause() = setPlayWhenReady(false)
    override fun seekToPrevious() {
        // Pinned native behavior, matching Android Media3 BasePlayer.seekToPrevious():
        // restart current track past the 3s threshold or when there is no previous item.
        delegate.seekToPrevious()
    }
    override fun setPlayWhenReady(playWhenReady: Boolean) {
        if (playWhenReady && delegate.playbackState == Player.STATE_IDLE && delegate.mediaItemCount > 0) {
            delegate.prepare()
        }
        requested = playWhenReady
        delegate.playWhenReady = playWhenReady
    }
}
