package com.biplov.skymere.gl

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLExt
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.biplov.skymere.scene.SceneLayout
import com.biplov.skymere.scene.SceneMotion
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.floor

/**
 * Draws the scene on a surface. It has its own thread, in step with the display, so busy screens cannot make the drag stutter. [onPainted] is called once, on that thread, when the first picture is on the screen.
 * An [easy] one sleeps from one picture to the next, which saves power where the scene is on the screen for hours. Whoever changes something then has to call [wake].
 */
class SceneDrawer(context: Context, private val motion: SceneMotion, private val easy: Boolean = false, private val onPainted: () -> Unit = {}) : Choreographer.FrameCallback {
    @Volatile var sceneLayout: SceneLayout? = null
    /** False while nobody can see it. */
    @Volatile private var active = false

    private val thread = HandlerThread("scene", android.os.Process.THREAD_PRIORITY_DISPLAY).apply { start() }
    private val handler = Handler(thread.looper)
    private val shaders = Shaders.load(context)

    // Everything below belongs to the drawing thread.
    private var display = EGL14.EGL_NO_DISPLAY
    private var context3d = EGL14.EGL_NO_CONTEXT
    private var config: EGLConfig? = null
    private var surface: Surface? = null
    private var window = EGL14.EGL_NO_SURFACE
    private var gl: SceneGl? = null
    private var width3d = 0
    private var height3d = 0
    private var scheduled = false
    private var last = 0L
    private var drawn = ""
    private var told = false

    fun setActive(on: Boolean) { active = on; if (on) wake() }
    /** Draws at the next chance, whatever was drawn before. */
    fun wake() { handler.post { last = 0; if (scheduled) { scheduled = false; Choreographer.getInstance().removeFrameCallback(this) }; schedule() } }
    /** Draws at once, even while it is hidden, and waits up to [ms] milliseconds for it, so that a new surface is not seen empty. */
    fun redraw(ms: Long) {
        val done = CountDownLatch(1)
        if (handler.post { sceneLayout?.let { if (window != EGL14.EGL_NO_SURFACE) { last = 0; paint(it, System.nanoTime()) } }; done.countDown() }) done.await(ms, TimeUnit.MILLISECONDS)
    }
    fun close() { handler.post { releaseAll(); thread.quitSafely() } }

    fun surfaceChanged(to: Surface, w: Int, h: Int) { handler.post { width3d = w; height3d = h; if (window == EGL14.EGL_NO_SURFACE) open(to) }; wake() }
    /** The surface is invalid once this returns, so it waits for the drawing thread. */
    fun surfaceDestroyed() { val done = CountDownLatch(1); if (handler.post { closeWindow(); done.countDown() }) done.await(2, TimeUnit.SECONDS) }

    private fun schedule() {
        if (scheduled || !active || window == EGL14.EGL_NO_SURFACE) return
        val wait = if (easy) untilNext() else 0; if (wait < 0) return
        scheduled = true; Choreographer.getInstance().run { if (wait > 0) postFrameCallbackDelayed(this@SceneDrawer, wait) else postFrameCallback(this@SceneDrawer) }
    }
    /** Milliseconds until the picture changes again, or less than 0 when it stays as it is. */
    private fun untilNext(): Long {
        if (last == 0L || motion.busy || gl?.turning == true) return 0
        if (motion.still) return -1
        val beats = if (quick()) 24 else 12; val due = (floor(motion.clock * beats + .001) + 1) / beats - motion.clock
        return (due * 1000 - (System.nanoTime() - last) / 1e6).toLong().coerceAtLeast(0)
    }
    /** At rest the picture changes only 12 times a second, 24 in rain, so most display frames need no drawing at all. */
    private fun quick() = motion.place.train || motion.day.levels(motion.hour).rain > .02

    override fun doFrame(now: Long) {
        scheduled = false
        if (!active || window == EGL14.EGL_NO_SURFACE) return
        if (!easy) schedule()
        sceneLayout?.let { paint(it, now) }
        if (easy && sceneLayout != null) schedule()
    }

    private fun paint(l: SceneLayout, now: Long) {
        val fresh = last == 0L; var left = if (fresh) 0.0 else ((now - last) / 1e9).coerceIn(0.0, if (easy) .25 else .06); last = now
        do { motion.step(left); left -= .06 } while (left > 0) // a step takes at most .06
        val now0 = "${motion.worldTime} ${if (quick()) motion.rainTime else 0} ${motion.hour} ${System.identityHashCode(motion.place)} ${motion.still} ${System.identityHashCode(l)} ${motion.veil} ${motion.rise} ${motion.hush} ${motion.faded} ${motion.grey} ${motion.pull.key}"
        if (!fresh && !motion.busy && gl?.turning != true && now0 == drawn) return
        drawn = now0
        val g = gl ?: return
        g.draw(l, motion, width3d, height3d)
        if (!EGL14.eglSwapBuffers(display, window) && EGL14.eglGetError() == EGL14.EGL_CONTEXT_LOST) { val s = surface; releaseAll(); if (s != null && s.isValid) { open(s); last = 0 } }
        if (!told) { told = true; onPainted() }
    }

    private fun open(to: Surface) {
        surface = to
        if (display == EGL14.EGL_NO_DISPLAY) {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            EGL14.eglInitialize(display, IntArray(1), 0, IntArray(1), 0)
            val found = arrayOfNulls<EGLConfig>(1)
            EGL14.eglChooseConfig(display, intArrayOf(EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT, EGL14.EGL_NONE), 0, found, 0, 1, IntArray(1), 0)
            config = found[0]
            context3d = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
        }
        window = EGL14.eglCreateWindowSurface(display, config, to, intArrayOf(EGL14.EGL_NONE), 0)
        if (window == EGL14.EGL_NO_SURFACE || !EGL14.eglMakeCurrent(display, window, window, context3d)) {
            Log.e("Skymere", "No drawing surface: " + EGL14.eglGetError()); window = EGL14.EGL_NO_SURFACE; return
        }
        if (gl == null) gl = SceneGl(shaders)
    }

    private fun closeWindow() {
        if (window == EGL14.EGL_NO_SURFACE) return
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(display, window); window = EGL14.EGL_NO_SURFACE
    }

    private fun releaseAll() {
        closeWindow(); gl = null
        if (context3d != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context3d)
        context3d = EGL14.EGL_NO_CONTEXT; display = EGL14.EGL_NO_DISPLAY
    }
}

/** Shows the scene in the app. [onPainted] is called once, when the first picture is on the screen. */
@SuppressLint("ViewConstructor")
class SceneView(context: Context, motion: SceneMotion, onPainted: () -> Unit = {}) : SurfaceView(context), SurfaceHolder.Callback {
    private val drawer = SceneDrawer(context, motion) { post(onPainted) }
    var sceneLayout by drawer::sceneLayout
    init { holder.addCallback(this) }

    /** False while the app is in the background. */
    fun setActive(on: Boolean) = drawer.setActive(on)
    fun close() = drawer.close()
    override fun surfaceCreated(h: SurfaceHolder) {}
    override fun surfaceChanged(h: SurfaceHolder, format: Int, w: Int, hh: Int) = drawer.surfaceChanged(h.surface, w, hh)
    override fun surfaceDestroyed(h: SurfaceHolder) = drawer.surfaceDestroyed()
}
