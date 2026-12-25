package com.biplov.skymere.gl

import android.content.Context
import android.opengl.GLES30.*
import com.biplov.skymere.R
import com.biplov.skymere.art.drawLand
import com.biplov.skymere.scene.Frame
import com.biplov.skymere.scene.SceneLayout
import com.biplov.skymere.scene.SceneMotion
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The shader code in res/raw. */
class Shaders(val common: String, val still: String, val air: String, val print: String, val fade: String, val blur: String, val enlarge: String) {
    companion object {
        fun load(context: Context): Shaders {
            fun text(id: Int) = context.resources.openRawResource(id).bufferedReader().use { it.readText() }
            return Shaders(text(R.raw.common), text(R.raw.still), text(R.raw.air), text(R.raw.print), text(R.raw.fade), text(R.raw.blur), text(R.raw.enlarge))
        }
    }
}

/**
 * Draws the scene at pixel-grid size into small pictures, one on top of the other, then enlarges the last to the window with hard edges.
 * Every call must come from the thread that owns the GL context.
 */
class SceneGl(source: Shaders) {
    private val still = Program(source.common + source.still); private val air = Program(source.common + source.air); private val print = Program(source.common + source.print)
    private val fade = Program(source.common + source.fade); private val blur = Program(source.blur); private val enlarge = Program(source.enlarge)
    private val land = texture(); private val cells = texture(); private val clouds = texture()
    private val stillPic = Picture(); private val airPic = Picture(); private val printPic = Picture()
    /** The picture out of focus, across and then down. Made only while something lies over the scene. */
    private val acrossPic = Picture(); private val softPic = Picture()
    /** The day before this one, and the two on their way from one to the other. */
    private var oldPic = Picture(); private var foldPic = Picture()
    private var shownDay: com.biplov.skymere.scene.Day? = null
    private var shownBy: SceneMotion? = null
    private var turnedAt = -1e9
    /** True while one day dissolves into another. Then every frame counts. */
    var turning = false; private set
    private val quad = ByteBuffer.allocateDirect(24).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(floatArrayOf(-1f, -1f, 3f, -1f, -1f, 3f)); position(0) }
    private var layout: SceneLayout? = null
    private var seed = Int.MIN_VALUE
    private var grey = false
    private var look: com.biplov.skymere.art.Look? = null
    private lateinit var frame: Frame
    private lateinit var upload: ByteBuffer
    /** What the still picture was last drawn for. It is kept until the hour, the weather or a flash changes it. */
    private var stillFor = FloatArray(0)

    private fun prepare(l: SceneLayout, m: SceneMotion) {
        val place = m.place
        if (l == layout && place.seed == seed && place.look == look) return
        val old = layout
        if (old == null || old.w != l.w || old.h != l.h) {
            upload = ByteBuffer.allocateDirect(l.w * l.h * 4).order(ByteOrder.nativeOrder())
            stillPic.size(l.w, l.horizon); airPic.size(l.w, l.horizon); printPic.size(l.w, l.h); fill(cells, l.w, l.h, null)
        } else if (old.horizon != l.horizon) { stillPic.size(l.w, l.horizon); airPic.size(l.w, l.horizon) }
        val map = drawLand(l, place.seed, place.look)
        fill(land, l.w, l.h, ByteBuffer.allocateDirect(map.rgba.size).apply { put(map.rgba); position(0) })
        frame = Frame(l, map, place.seed, place.look)
        glBindTexture(GL_TEXTURE_2D, clouds)
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, 20, frame.cloudCount, 0, GL_RGBA, GL_FLOAT, ByteBuffer.allocateDirect(frame.clouds.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(frame.clouds); position(0) })
        layout = l; seed = place.seed; look = place.look; stillFor = FloatArray(0); shownDay = null; turning = false
    }

    /** How many rows the last picture was moved up. */
    val lift get() = frame.lift
    private var read: ByteBuffer? = null
    /** The picture itself, one red, green, blue, alpha group per cell from the top left. The next picture uses the same memory. */
    fun picture(l: SceneLayout, m: SceneMotion): ByteBuffer {
        paint(l, m)
        val out = read?.takeIf { it.capacity() == l.w * l.h * 4 } ?: ByteBuffer.allocateDirect(l.w * l.h * 4).order(ByteOrder.nativeOrder()).also { read = it }
        out.position(0); glBindFramebuffer(GL_FRAMEBUFFER, (if (turning) foldPic else printPic).frame); glReadPixels(0, 0, l.w, l.h, GL_RGBA, GL_UNSIGNED_BYTE, out); out.position(0)
        return out
    }

    fun draw(l: SceneLayout, m: SceneMotion, viewWidth: Int, viewHeight: Int) {
        paint(l, m)
        val veil = m.veil; val spread = l.blur; val lift = frame.lift.toFloat(); val now = if (turning) foldPic else printPic
        if (veil > 0) {
            if (softPic.w != l.w || softPic.h != l.h) {
                acrossPic.size(l.w, l.h); softPic.size(l.w, l.h); glBindTexture(GL_TEXTURE_2D, softPic.texture)
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
            }
            for ((from, to) in arrayOf(now to acrossPic, acrossPic to softPic)) {
                glBindFramebuffer(GL_FRAMEBUFFER, to.frame); glViewport(0, 0, l.w, l.h); blur.use(quad); bind(0, from.texture); glUniform1i(blur["picture"], 0)
                glUniform1f(blur["veil"], veil); glUniform1f(blur["spread"], spread); glUniform1f(blur["lift"], lift); glUniform2f(blur["along"], if (to === acrossPic) 1f else 0f, if (to === acrossPic) 0f else 1f)
                glDrawArrays(GL_TRIANGLES, 0, 3)
            }
        }
        glBindFramebuffer(GL_FRAMEBUFFER, 0); glViewport(0, 0, viewWidth, viewHeight); enlarge.use(quad); bind(0, now.texture); bind(1, if (veil > 0) softPic.texture else now.texture)
        glUniform1i(enlarge["picture"], 0); glUniform1i(enlarge["soft"], 1); glUniform1f(enlarge["veil"], veil); glUniform1f(enlarge["spread"], spread); glUniform1f(enlarge["lift"], lift); glUniform1f(enlarge["cell"], l.cell.toFloat()); glUniform1f(enlarge["high"], viewHeight.toFloat())
        glDrawArrays(GL_TRIANGLES, 0, 3)
    }

    private fun paint(l: SceneLayout, m: SceneMotion) {
        prepare(l, m)
        if (m !== shownBy) { shownBy = m; shownDay = null; turnedAt = -1e9; turning = false } // another small scene: nothing to dissolve from
        val day = m.day
        if (day !== shownDay || grey != m.grey) { if (shownDay != null && !m.still) keepOld(l, m) ; shownDay = day; grey = m.grey }
        frame.draw(m)
        val v = frame.values
        send(l)
        // Slot 45 is the moving clock, 46 and 47 only choose colours: none of them touches the still picture.
        val key = v.copyOf(48).also { it[45] = 0f; it[46] = 0f; it[47] = 0f }
        if (!key.contentEquals(stillFor)) { bind(2, clouds); pass(still, stillPic, v) { glUniform1i(it["clouds"], 2) }; stillFor = key }
        bind(2, stillPic.texture); pass(air, airPic, v) { glUniform1i(it["still"], 2) }
        bind(2, airPic.texture)
        ink(printPic, v)
        val done = (m.clock - turnedAt) / TURN; turning = done < 1 && !m.still
        if (turning) { bind(2, oldPic.texture); bind(3, printPic.texture); pass(fade, foldPic, v) { glUniform1i(it["before"], 2); glUniform1i(it["after"], 3); glUniform1f(it["done"], done.toFloat()) } }
    }
    private fun ink(to: Picture, v: FloatArray) = pass(print, to, v) { glUniform1i(it["air"], 2); glUniform1f(it["grey"], if (grey) 1f else 0f); glUniform3fv(it["A[0]"], 4, frame.palette.a.floats, 0); glUniform3fv(it["B[0]"], 4, frame.palette.b.floats, 0) }
    private fun send(l: SceneLayout) {
        upload.position(0); upload.put(frame.cells); upload.position(0)
        bind(0, land); bind(1, cells); glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, l.w, l.h, GL_RGBA, GL_UNSIGNED_BYTE, upload)
    }

    /** Remembers the last picture before another day takes its place. Digits and bars are left out, or they would show twice. */
    private fun keepOld(l: SceneLayout, m: SceneMotion) {
        if (oldPic.w != l.w || oldPic.h != l.h) { oldPic.size(l.w, l.h); foldPic.size(l.w, l.h) }
        if (turning) oldPic = foldPic.also { foldPic = oldPic } // changed again halfway: go on from what is on the screen
        else { frame.hush(); send(l); bind(2, airPic.texture); ink(oldPic, frame.values) }
        turnedAt = m.clock
    }

    private fun pass(p: Program, to: Picture, values: FloatArray, more: (Program) -> Unit) {
        glBindFramebuffer(GL_FRAMEBUFFER, to.frame); glViewport(0, 0, to.w, to.h); p.use(quad)
        glUniform4fv(p["F[0]"], Frame.COUNT, values, 0); glUniform1i(p["land"], 0); glUniform1i(p["cells"], 1); more(p)
        glDrawArrays(GL_TRIANGLES, 0, 3)
    }
    private fun bind(slot: Int, texture: Int) { glActiveTexture(GL_TEXTURE0 + slot); glBindTexture(GL_TEXTURE_2D, texture) }
    private fun fill(texture: Int, w: Int, h: Int, data: ByteBuffer?) { glBindTexture(GL_TEXTURE_2D, texture); glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, data) }

    /** A texture that can be drawn into. */
    private inner class Picture {
        val texture = texture()
        val frame = IntArray(1).also { glGenFramebuffers(1, it, 0) }[0]
        var w = 0; var h = 0
        fun size(w: Int, h: Int) {
            this.w = w; this.h = h; fill(texture, w, h, null)
            glBindFramebuffer(GL_FRAMEBUFFER, frame); glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0)
        }
    }

    private companion object { /** Seconds one day takes to dissolve into another. */ const val TURN = .34 }

    private fun texture(): Int {
        val id = IntArray(1).also { glGenTextures(1, it, 0) }[0]
        glBindTexture(GL_TEXTURE_2D, id)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        return id
    }

    private class Program(fragment: String) {
        private val id = glCreateProgram()
        private val places = HashMap<String, Int>()
        init {
            for ((type, source) in listOf(GL_VERTEX_SHADER to "#version 300 es\nin vec2 a;void main(){gl_Position=vec4(a,0.,1.);}", GL_FRAGMENT_SHADER to fragment)) {
                val s = glCreateShader(type); glShaderSource(s, source); glCompileShader(s)
                val ok = IntArray(1); glGetShaderiv(s, GL_COMPILE_STATUS, ok, 0)
                check(ok[0] != 0) { "Shader did not compile: " + glGetShaderInfoLog(s) }
                glAttachShader(id, s)
            }
            glBindAttribLocation(id, 0, "a"); glLinkProgram(id)
            val ok = IntArray(1); glGetProgramiv(id, GL_LINK_STATUS, ok, 0)
            check(ok[0] != 0) { "Scene shader failed: " + glGetProgramInfoLog(id) }
        }
        operator fun get(name: String): Int = places.getOrPut(name) { glGetUniformLocation(id, name) }
        fun use(quad: java.nio.FloatBuffer) { glUseProgram(id); glEnableVertexAttribArray(0); glVertexAttribPointer(0, 2, GL_FLOAT, false, 0, quad) }
    }
}
