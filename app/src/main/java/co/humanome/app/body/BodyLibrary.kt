package co.humanome.app.body

import android.content.res.AssetManager
import co.humanome.app.data.Atlas
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/** One part as drawn: its place in the atlas, its tissue colour, its box in metres and its run of indices. */
class PartMesh(val index: Int, val key: String, val system: String, val color: Int, val isSheet: Boolean, val box: FloatArray, val first: Int, val count: Int)

/** A layer of the body in two streams, ready for the graphics memory (the format is in tools/export-body.mjs). */
class SystemMesh(
    val id: String,
    val lo: FloatArray,
    val size: FloatArray,
    val vertices: ByteBuffer,
    val vertexCount: Int,
    val indices: ByteBuffer,
    val indexCount: Int,
    val parts: List<PartMesh>,
) {
    companion object {
        const val STRIDE = 12
    }
}

/** Reads each layer once and keeps it: the body and every quiz draw the same meshes. */
class BodyLibrary(private val assets: AssetManager, private val atlas: Atlas) {
    @Serializable
    private class Entry(val i: Int, val c: String, val b: List<Float>, val f: Int, val n: Int, val e: Int = 0)

    @Serializable
    private class Header(val system: String, val lo: List<Float>, val hi: List<Float>, val v: Int, val n: Int, val vo: Int, val io: Int, val parts: List<Entry>)

    private val loaded = HashMap<String, SystemMesh>()

    /** Blocking: call it off the main thread. */
    @Synchronized
    fun mesh(system: String): SystemMesh = loaded.getOrPut(system) { read(system) }

    @Synchronized
    fun ready(system: String): SystemMesh? = loaded[system]

    private fun read(system: String): SystemMesh {
        val file = map("models/$system.hmb").order(ByteOrder.LITTLE_ENDIAN)
        check(file.getInt(0) == 0x31424D48) { "$system is not a body file" }
        val length = file.getInt(4)
        val text = ByteArray(length).also { file.duplicate().position(8).let { f -> (f as ByteBuffer).get(it) } }
        val head = Json.decodeFromString(Header.serializer(), text.decodeToString())
        val base = 8 + length
        val lo = head.lo.toFloatArray()
        return SystemMesh(
            id = system,
            lo = lo,
            size = FloatArray(3) { head.hi[it] - lo[it] },
            vertices = file.part(base + head.vo, head.v * SystemMesh.STRIDE),
            vertexCount = head.v,
            indices = file.part(base + head.io, head.n * 4),
            indexCount = head.n,
            parts = head.parts.map { PartMesh(it.i, atlas.parts[it.i].k, system, it.c.removePrefix("#").toInt(16), it.e == 1, it.b.toFloatArray(), it.f, it.n) },
        )
    }

    private fun ByteBuffer.part(at: Int, length: Int): ByteBuffer {
        val d = duplicate()
        d.position(at)
        d.limit(at + length)
        return d.slice().order(ByteOrder.LITTLE_ENDIAN)
    }

    /** The files are stored unpacked in the package, so they are mapped and never copied. */
    private fun map(path: String): ByteBuffer = assets.openFd(path).use { fd ->
        FileInputStream(fd.fileDescriptor).channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
    }
}
