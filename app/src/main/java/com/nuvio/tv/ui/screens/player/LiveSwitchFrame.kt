package com.nuvio.tv.ui.screens.player

import android.graphics.Bitmap
import android.view.View
import androidx.media3.ui.PlayerView

/**
 * RCTV (owner): a live channel turning to its other version by itself keeps its last picture on
 * screen (frozen, at the same size and zoom) until the other version shows its own, instead of the
 * loading screen with the channel's logo: the change looks like a short pause. Only the picture
 * shown changes; how the channel connects, buffers and switches is the same.
 */
internal class LiveSwitchFrame(val bitmap: Bitmap, val scaleX: Float, val scaleY: Float) {
    companion object {
        /** The other version gets this long to show its picture; after it, the usual loading screen. */
        const val MAX_MS = 10_000L

        /** Sharp enough on the TV for the moment it stays (and small enough for its memory). */
        private const val MAX_WIDTH = 1280

        suspend fun grab(view: PlayerView?): LiveSwitchFrame? {
            val playerView = view ?: return null
            val bitmap = LiveFrameGrab.grab(playerView, maxWidth = MAX_WIDTH) ?: return null
            // The picture's zoom (Fit, Crop, Stretch...) is on the video's frame (applyExoAspectMode).
            val zoomed: View? = playerView.findViewById<View>(androidx.media3.ui.R.id.exo_content_frame)
                ?: playerView.videoSurfaceView
            return LiveSwitchFrame(bitmap, zoomed?.scaleX ?: 1f, zoomed?.scaleY ?: 1f)
        }
    }
}
