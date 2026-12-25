package com.biplov.skymere

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.biplov.skymere.art.ArtMap
import com.biplov.skymere.art.drawLand
import com.biplov.skymere.gl.Painter
import com.biplov.skymere.gl.Print
import com.biplov.skymere.scene.*
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream

/**
 * Stands in for the graphics chip. It can write down what has to be drawn in build/paint, and shows a picture from there if one has been made with the app's own shaders.
 * Without one a scene is one flat colour, which is all that most tests need.
 */
class BookPainter(var writing: Boolean = false) : Painter {
    private val book = File("build/paint"); private var land: Triple<SceneLayout, ScenePlace, Pair<ArtMap, Frame>>? = null
    var closed = false; private set
    /** After so many pictures it waits until [more] is complete. */
    var most = Int.MAX_VALUE; var more = CompletableDeferred(Unit)
    override suspend fun paint(l: SceneLayout, m: SceneMotion, seconds: Double, into: Bitmap?): Print {
        if (most-- <= 0) more.await()
        var left = seconds; do { m.step(left); left -= .06 } while (left > 0)
        return draw(l, m)
    }
    fun draw(l: SceneLayout, m: SceneMotion): Print {
        val p = m.place; if (!writing) return Print(flat(l, m.palette()), 0)
        val (map, f) = land?.takeIf { it.first == l && it.second.seed == p.seed && it.second.look == p.look }?.third ?: drawLand(l, p.seed, p.look).let { it to Frame(l, it, p.seed, p.look) }.also { land = Triple(l, p, it) }
        f.draw(m); val clouds = ByteBuffer.allocate(f.clouds.size * 4).order(ByteOrder.LITTLE_ENDIAN).also { it.asFloatBuffer().put(f.clouds) }.array()
        val facts = """{"w":${l.w},"h":${l.h},"horizon":${l.horizon},"lift":${f.lift},"grey":${if (m.grey) 1 else 0},"clouds":${f.cloudCount},"F":[${f.values.joinToString()}],"A":[${f.palette.a.floats.joinToString()}],"B":[${f.palette.b.floats.joinToString()}]}"""
        val key = MessageDigest.getInstance("SHA-1").apply { update(SHADERS); update(facts.toByteArray()); update(f.cells); update(map.rgba) }.digest().take(10).joinToString("") { "%02x".format(it) }
        val png = File(book, "$key.png"); if (png.exists()) return Print(BitmapFactory.decodeFile(png.path).copy(Bitmap.Config.ARGB_8888, true), f.lift)
        book.mkdirs(); GZIPOutputStream(File(book, "$key.bin").outputStream()).use { it.write(map.rgba); it.write(f.cells); it.write(clouds) }; File(book, "$key.json").writeText(facts)
        return Print(flat(l, f.palette), f.lift)
    }
    private fun flat(l: SceneLayout, p: Palette) = Bitmap.createBitmap(l.w, l.h, Bitmap.Config.ARGB_8888).apply { eraseColor(p.ink(1) or (0xFF shl 24)) }
    override fun close() { closed = true }
    private companion object { /** A picture is only good for the shaders it was drawn with. */ val SHADERS = listOf("common.glsl", "still.frag", "air.frag", "print.frag").joinToString("") { File("src/main/res/raw/$it").readText() }.toByteArray() }
}
