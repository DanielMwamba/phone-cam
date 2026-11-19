package com.phonecam.app.ui.home

import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * The camera picture, drawn by Camera2 straight into a TextureView (no frame copy in Kotlin).
 *
 * The SurfaceTexture is handed to the streaming session. When the view goes away (screen off),
 * [onTextureDestroyed] gets it and we return false: the session releases it only after the
 * camera has stopped drawing into it, otherwise the camera would hit an abandoned surface.
 */
@Composable
fun CameraPreview(
    onTextureAvailable: (SurfaceTexture) -> Unit,
    onTextureDestroyed: (SurfaceTexture) -> Unit,
    modifier: Modifier = Modifier,
) {
    val available = rememberUpdatedState(onTextureAvailable)
    val destroyed = rememberUpdatedState(onTextureDestroyed)
    AndroidView(
        modifier = modifier,
        factory = { context ->
            TextureView(context).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                        applyLandscapeTransform(this@apply, w, h)
                        available.value(st)
                    }

                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) =
                        applyLandscapeTransform(this@apply, w, h)

                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                        destroyed.value(st)
                        return false // released by the session once the camera let go of it
                    }

                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                }
                addOnLayoutChangeListener { v, l, t, r, b, _, _, _, _ ->
                    applyLandscapeTransform(v as TextureView, r - l, b - t)
                }
            }
        },
    )
}

/**
 * The camera fills a preview SurfaceTexture upright for the phone held in PORTRAIT. In landscape
 * the TextureView must rotate it back and rescale it, or the picture shows turned 90 degrees and
 * stretched. (The encoder surface needs none of this: it gets the sensor image, already
 * landscape.) Same math as Google's Camera2Basic sample; the stream is always 16:9.
 */
private fun applyLandscapeTransform(view: TextureView, viewWidth: Int, viewHeight: Int) {
    if (viewWidth == 0 || viewHeight == 0) return
    val rotation = view.display?.rotation ?: return
    val bufferWidth = 16f
    val bufferHeight = 9f
    val matrix = Matrix()
    val viewRect = RectF(0f, 0f, viewWidth.toFloat(), viewHeight.toFloat())
    val bufferRect = RectF(0f, 0f, bufferHeight, bufferWidth)
    val cx = viewRect.centerX()
    val cy = viewRect.centerY()
    if (rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270) {
        bufferRect.offset(cx - bufferRect.centerX(), cy - bufferRect.centerY())
        matrix.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL)
        val scale = maxOf(viewHeight / bufferHeight, viewWidth / bufferWidth)
        matrix.postScale(scale, scale, cx, cy)
        matrix.postRotate(90f * (rotation - 2), cx, cy)
    } else if (rotation == Surface.ROTATION_180) {
        matrix.postRotate(180f, cx, cy)
    }
    view.setTransform(matrix)
}
