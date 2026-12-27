package com.airmesh.ui

import android.graphics.Bitmap
import android.graphics.HardwareRenderer
import android.graphics.PixelFormat
import android.graphics.RenderNode
import android.media.ImageReader
import android.view.View
import android.view.WindowManager
import android.view.inspector.WindowInspector
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import com.airmesh.language.Language
import com.airmesh.ui.kit.LocalSky
import com.airmesh.ui.kit.nightSky
import com.airmesh.ui.kit.rememberSky
import com.airmesh.ui.theme.AirMeshTheme
import com.airmesh.ui.theme.Palette
import java.io.File

typealias Stage = AndroidComposeTestRule<*, out ComponentActivity>

/** Where the pictures end up, for looking at them. */
private val Folder = File("build/frames")

/** The [content] in front of the night sky, in [language] or else in the one of the phone. */
fun Stage.show(language: Language? = null, content: @Composable () -> Unit) {
    mainClock.autoAdvance = false
    setContent {
        Speaking(language) {
            AirMeshTheme {
                CompositionLocalProvider(LocalNow provides Samples.now, LocalSky provides rememberSky()) {
                    Box(Modifier.fillMaxSize().background(Palette.Night).nightSky()) { content() }
                }
            }
        }
    }
}

/**
 * Draws every window of the app, dialogs and sheets included, the way they lie on top of each other. It goes through
 * the renderer that phones use, because layers and blending work differently without it.
 */
fun Stage.shoot(name: String, scale: Float = 0.5f): Bitmap = runOnUiThread {
    val roots: List<View> = WindowInspector.getGlobalWindowViews()
    val width = (roots.first().width * scale).toInt()
    val height = (roots.first().height * scale).toInt()
    val node = RenderNode("frame").apply { setPosition(0, 0, width, height) }
    val canvas = node.beginRecording()
    canvas.scale(scale, scale)
    for (root in roots) {
        val params = root.layoutParams as? WindowManager.LayoutParams
        if (params != null && params.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND != 0) {
            canvas.drawColor(((params.dimAmount * 255).toInt() shl 24))
        }
        val place = IntArray(2).also(root::getLocationOnScreen)
        canvas.save()
        canvas.translate(place[0].toFloat(), place[1].toFloat())
        root.draw(canvas)
        canvas.restore()
    }
    node.endRecording()
    val picture = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 1).use { reader ->
        val renderer = HardwareRenderer()
        renderer.setSurface(reader.surface)
        renderer.setContentRoot(node)
        renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()
        val bitmap = reader.acquireNextImage().use { image ->
            val plane = image.planes[0]
            val wide = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, height, Bitmap.Config.ARGB_8888)
            wide.copyPixelsFromBuffer(plane.buffer)
            Bitmap.createBitmap(wide, 0, 0, width, height)
        }
        renderer.destroy()
        bitmap
    }
    val file = File(Folder, "$name.png").apply { parentFile!!.mkdirs() }
    file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    picture
}
