package com.biplov.skymere.gl

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Choreographer
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.biplov.skymere.scene.SceneLayout
import com.biplov.skymere.scene.SceneMotion
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Shows the scene. It has its own drawing thread, in step with the display, so busy screens cannot make the drag stutter. [onPainted] is called once, when the first picture is on the screen. */
@SuppressLint("ViewConstructor")
class SceneView(context: Context, private val motion: SceneMotion, private val onPainted: () -> Unit = {}) : SurfaceView(context), SurfaceHolder.Callback, Choreographer.FrameCallback {
    @Volatile var sceneLayout: SceneLayout? = null
    /** False while the app is in the background. */
    @Volatile private var active = false

    private val thread = HandlerThread("scene", android.os.Process.THREAD_PRIORITY_DISPLAY).apply { start() }
    private val handler = Handler(thread.looper)
    private val shaders = Shaders.load(context)

    // Everything below belongs to the drawing thread.
    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context3d: EGLContext = EGL14.EGL_NO_CONTEXT
    private var config: EGLConfig? = null
    private var window: EGLSurface = EGL14.EGL_NO_SURFACE
    private var gl: SceneGl? = null
    private var width3d = 0
    private var height3d = 0
    private var scheduled = false
    private var last = 0L
    private var drawn = ""
    private var told = false

    init { holder.addCallback(this) }

    fun setActive(on: Boolean) { active = on; if (on) handler.post { last = 0; schedule() } }
    fun close() { handler.post { releaseAll(); thread.quitSafely() } }

    override fun surfaceCreated(h: SurfaceHolder) {}
    override fun surfaceChanged(h: SurfaceHolder, format: Int, w: Int, hh: Int) {
        val surface = h.surface
        handler.post { width3d = w; height3d = hh; if (window == EGL14.EGL_NO_SURFACE) open(surface); last = 0; schedule() }
    }
    override fun surfaceDestroyed(h: SurfaceHolder) { // the surface is invalid once this returns, so wait for the drawing thread
        val done = CountDownLatch(1)
        if (handler.post { closeWindow(); done.countDown() }) done.await(2, TimeUnit.SECONDS)
    }

    private fun schedule() {
        if (scheduled || !active || window == EGL14.EGL_NO_SURFACE) return
        scheduled = true; Choreographer.getInstance().postFrameCallback(this)
    }

    override fun doFrame(now: Long) {
        scheduled = false
        val l = sceneLayout
        if (!active || window == EGL14.EGL_NO_SURFACE) return
        schedule()
        if (l == null) return
        val dt = if (last == 0L) 0.0 else (now - last) / 1e9
        val fresh = last == 0L; last = now; motion.step(dt)
        // At rest the picture changes only 12 times a second, 24 in rain, so most display frames need no drawing at all.
        val quick = motion.place.train || motion.day.levels(motion.hour).rain > .02
        val now0 = "${motion.worldTime} ${if (quick) motion.rainTime else 0} ${motion.hour} ${System.identityHashCode(motion.place)} ${motion.still} ${System.identityHashCode(l)} ${motion.veil} ${motion.rise} ${motion.grey}"
        if (!fresh && !motion.busy && gl?.turning != true && now0 == drawn) return
        drawn = now0
        val g = gl ?: return
        g.draw(l, motion, width3d, height3d)
        if (!EGL14.eglSwapBuffers(display, window) && EGL14.eglGetError() == EGL14.EGL_CONTEXT_LOST) { val s = holder.surface; releaseAll(); if (s.isValid) { open(s); last = 0 } }
        if (!told) { told = true; post(onPainted) }
    }

    private fun open(surface: android.view.Surface) {
        if (display == EGL14.EGL_NO_DISPLAY) {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            EGL14.eglInitialize(display, IntArray(1), 0, IntArray(1), 0)
            val found = arrayOfNulls<EGLConfig>(1)
            EGL14.eglChooseConfig(display, intArrayOf(EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT, EGL14.EGL_NONE), 0, found, 0, 1, IntArray(1), 0)
            config = found[0]
            context3d = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
        }
        window = EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0)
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
