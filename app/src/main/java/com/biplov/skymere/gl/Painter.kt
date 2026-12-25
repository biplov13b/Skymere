package com.biplov.skymere.gl

import android.content.Context
import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLExt
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import com.biplov.skymere.scene.SceneLayout
import com.biplov.skymere.scene.SceneMotion
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** A painted scene, one pixel for each cell. Its first [lift] rows lie above the window. */
class Print(val bitmap: Bitmap, val lift: Int)

/** Paints scenes off screen, for the small phones of the welcome and for the widgets. */
interface Painter {
    /** Moves [m] on by [seconds] and paints it, over [into] when that has the right size. Null when this phone cannot. */
    suspend fun paint(l: SceneLayout, m: SceneMotion, seconds: Double = 0.0, into: Bitmap? = null): Print?
    fun close()
}

/** Uses the same shaders as the big scene, on a thread of its own. */
class GlPainter(context: Context) : Painter {
    private val thread = HandlerThread("painter", android.os.Process.THREAD_PRIORITY_DEFAULT).apply { start() }
    private val handler = Handler(thread.looper)
    private val shaders = Shaders.load(context)
    private var display = EGL14.EGL_NO_DISPLAY
    private var surface = EGL14.EGL_NO_SURFACE
    private var context3d = EGL14.EGL_NO_CONTEXT
    private var gl: SceneGl? = null

    override suspend fun paint(l: SceneLayout, m: SceneMotion, seconds: Double, into: Bitmap?): Print? = suspendCancellableCoroutine { done ->
        val posted = handler.post {
            val print = if (!done.isActive) null else try {
                var left = seconds; do { m.step(left); left -= .06 } while (left > 0) // a step takes at most .06
                open()?.let { g -> val b = into?.takeIf { it.width == l.w && it.height == l.h } ?: Bitmap.createBitmap(l.w, l.h, Bitmap.Config.ARGB_8888); b.copyPixelsFromBuffer(g.picture(l, m)); Print(b, g.lift) }
            } catch (e: RuntimeException) { Log.e("Skymere", "Could not paint a small scene", e); null }
            if (done.isActive) done.resume(print)
        }
        if (!posted && done.isActive) done.resume(null)
    }

    private fun open(): SceneGl? {
        gl?.let { return it }
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY); EGL14.eglInitialize(display, IntArray(1), 0, IntArray(1), 0)
        val found = arrayOfNulls<EGLConfig>(1)
        EGL14.eglChooseConfig(display, intArrayOf(EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE), 0, found, 0, 1, IntArray(1), 0)
        context3d = EGL14.eglCreateContext(display, found[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
        surface = EGL14.eglCreatePbufferSurface(display, found[0], intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
        if (!EGL14.eglMakeCurrent(display, surface, surface, context3d)) { Log.e("Skymere", "No surface to paint on: " + EGL14.eglGetError()); return null }
        return SceneGl(shaders).also { gl = it }
    }

    override fun close() {
        handler.post {
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
                if (context3d != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context3d)
            }
            gl = null; thread.quitSafely()
        }
    }
}
