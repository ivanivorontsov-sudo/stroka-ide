package org.ivanivorontsov.stroka.res

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64

class Model3DTest {
    private val cubeObj = """
        # cube
        v 0 0 0
        v 1 0 0
        v 1 1 0
        v 0 1 0
        v 0 0 1
        v 1 0 1
        v 1 1 1
        v 0 1 1
        f 1 2 3 4
        f 5 6 7 8
        f 1/1/1 2/2/2 6/6/6 5/5/5
        f 2 3 7 6
        f 3 4 8 7
        f -4 -1 -5 -8
    """.trimIndent()

    @Test fun objCube() {
        val w = Model3D.load("cube.obj", cubeObj.toByteArray())!!
        assertEquals(8, w.vertexCount)
        assertEquals(12, w.edges.size / 2)
        assertEquals(12, w.triangles)
    }

    private fun tri(): FloatArray = floatArrayOf(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f)

    @Test fun stlAsciiAndBinary() {
        val ascii = "solid t\nfacet normal 0 0 1\nouter loop\nvertex 0 0 0\nvertex 1 0 0\nvertex 0 1 0\nendloop\nendfacet\nendsolid t\n"
        val a = Model3D.load("t.stl", ascii.toByteArray())!!
        assertEquals(3, a.vertexCount); assertEquals(3, a.edges.size / 2)
        val b = ByteBuffer.allocate(84 + 50 * 2).order(ByteOrder.LITTLE_ENDIAN)
        b.position(80); b.putInt(2)
        repeat(2) { b.putFloat(0f); b.putFloat(0f); b.putFloat(1f); tri().forEach { b.putFloat(it) }; b.putShort(0) }
        val w = Model3D.load("t.stl", b.array())!!
        assertEquals(3, w.vertexCount); assertEquals(2, w.triangles)
    }

    private fun gltfJson(uri: String?) = """
        {"asset":{"version":"2.0"},
         "buffers":[{${if (uri != null) "\"uri\":\"$uri\"," else ""}"byteLength":42}],
         "bufferViews":[{"buffer":0,"byteOffset":0,"byteLength":36},{"buffer":0,"byteOffset":36,"byteLength":6}],
         "accessors":[{"bufferView":0,"componentType":5126,"count":3,"type":"VEC3"},{"bufferView":1,"componentType":5123,"count":3,"type":"SCALAR"}],
         "meshes":[{"primitives":[{"attributes":{"POSITION":0},"indices":1}]}]}
    """.trimIndent()

    private fun bin(): ByteArray {
        val b = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        tri().forEach { b.putFloat(it) }
        b.putShort(0); b.putShort(1); b.putShort(2); b.putShort(0)
        return b.array().copyOf(42)
    }

    @Test fun gltfEmbeddedExternalAndGlb() {
        val data = "data:application/octet-stream;base64," + Base64.getEncoder().encodeToString(bin())
        val w = Model3D.load("m.gltf", gltfJson(data).toByteArray())!!
        assertEquals(3, w.vertexCount); assertEquals(1, w.triangles)
        val ext = Model3D.load("m.gltf", gltfJson("m.bin").toByteArray()) { if (it == "m.bin") bin() else null }!!
        assertEquals(3, ext.edges.size / 2)
        val json = gltfJson(null).toByteArray().let { j -> j + ByteArray((4 - j.size % 4) % 4) { ' '.code.toByte() } }
        val binChunk = bin().let { it + ByteArray((4 - it.size % 4) % 4) }
        val out = ByteArrayOutputStream()
        fun i32(v: Int) = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()
        out.write(i32(0x46546C67)); out.write(i32(2)); out.write(i32(12 + 8 + json.size + 8 + binChunk.size))
        out.write(i32(json.size)); out.write(i32(0x4E4F534A)); out.write(json)
        out.write(i32(binChunk.size)); out.write(i32(0x004E4942)); out.write(binChunk)
        val g = Model3D.load("m.glb", out.toByteArray())!!
        assertEquals(3, g.vertexCount); assertEquals(1, g.triangles)
    }
}
