package com.esf.calisthenics.core.domain.avatar

/**
 * Everything one body (male or female) can be made of, read from `parts_*.bin` (written by tools/makehuman/pack.py):
 * skeleton, body, age and weight shapes, face shapes, hair, brows, lashes, eyes and clothes.
 *
 * Numbers are little endian. Points are glTF model space (Y up) in 1/20000 m around a height of 0.9 m, offsets in
 * 1/100000 m.
 */
class AthleteParts(private val b: ByteArray) {
    /** Offsets of a face shape for the body points it moves. */
    class Shape(val index: IntArray, val offset: FloatArray)

    class Zone(val id: Int, val triangles: IntArray)

    /**
     * Points that hang on three body points ([ref], [weight]), so they follow every shape and pose of the body.
     * [own]: offsets for each shape (age shapes first), for the eyes, which move as a whole.
     */
    class Part(
        val name: String, val position: FloatArray, val ref: IntArray, val weight: FloatArray, val uv: FloatArray?,
        val shade: ByteArray, val zones: List<Zone>, val hides: ByteArray?, val hidesLow: ByteArray?, val own: List<FloatArray>?,
    ) {
        val points get() = position.size / 3
    }

    private var at = 0
    private fun u8() = b[at++].toInt() and 0xff
    private fun u16() = u8() or (u8() shl 8)
    private fun i16() = u16().toShort().toInt()
    private fun text() = u16().let { n -> b.decodeToString(at, at + n).also { at += n } }
    private fun bytes(n: Int) = b.copyOfRange(at, at + n).also { at += n }
    private fun points(n: Int) = FloatArray(n * 3) { i -> i16() / 20000f + if (i % 3 == 1) 0.9f else 0f }
    private fun offsets(n: Int) = FloatArray(n * 3) { i16() / 100000f }

    /** glTF nodes of the skeleton as JSON, joined with commas. */
    val skeletonJson: String
    val rootNode: Int
    val joints: IntArray
    /** Inverse bind matrices, as glTF stores them. */
    val inverseBind: ByteArray
    val body: FloatArray
    val bodyJoints: ByteArray
    val bodyWeights: ByteArray
    /** Age and weight shapes, in the order of [BodyShape.weights]. */
    val ageShapes: List<FloatArray>
    val faceShapes: Map<String, Shape>
    val parts: Map<String, Part>

    init {
        require(b.decodeToString(0, 4) == "ESFA" && b[4].toInt() == 1) { "Not an athlete parts file" }
        at = 5
        skeletonJson = text()
        rootNode = u8()
        joints = IntArray(u8()) { u8() }
        inverseBind = bytes(joints.size * 64)
        val n = u16()
        body = points(n)
        bodyJoints = bytes(n * 4)
        bodyWeights = bytes(n * 4)
        ageShapes = List(AGE_SHAPES) { offsets(n) }
        faceShapes = List(u8()) {
            val name = text()
            val index = IntArray(u16()) { u16() }
            name to Shape(index, offsets(index.size))
        }.toMap()
        parts = List(u16()) { part(n) }.associateBy { it.name }
        check(at == b.size) { "Unread bytes in the parts file" }
    }

    private fun part(bodyPoints: Int): Part {
        val name = text()
        val n = u16()
        val position = points(n)
        val ref = IntArray(n * 3) { u16() }
        val weight = FloatArray(n * 3)
        for (i in 0 until n) {
            weight[i * 3] = u8() / 255f
            weight[i * 3 + 1] = u8() / 255f
            weight[i * 3 + 2] = (1f - weight[i * 3] - weight[i * 3 + 1]).coerceAtLeast(0f)
        }
        val uv = if (u8() == 1) FloatArray(n * 2) { u16() / 65535f } else null
        val shade = bytes(n)
        val zones = List(u8()) { Zone(u8(), IntArray(u16() * 3) { u16() }) }
        val hides = if (u8() == 1) bytes((bodyPoints + 7) / 8) else null
        val low = if (u8() == 1) bytes((bodyPoints + 7) / 8) else null
        val own = if (u8() == 1) List(AGE_SHAPES + faceShapes.size) { offsets(n) } else null
        return Part(name, position, ref, weight, uv, shade, zones, hides, low, own)
    }

    private companion object { const val AGE_SHAPES = 4 }
}
