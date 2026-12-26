package com.esf.calisthenics.core.avatar3d

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * The athlete of this phone as it was last painted, so that opening the app only has to read it. Painting takes longer
 * than everything else that does not need the 3D engine.
 *
 * One file in the cache folder, which Android may empty at any time. It belongs to one look and one installed version:
 * for any other the athlete is painted again.
 */
internal object AthleteFile {
    /** [crop]: the strands of short hair, for those who have it. */
    class Kept(val glb: ByteArray, val body: Bitmap, val face: Bitmap, val crop: Bitmap?)

    private const val FORMAT = 1

    private fun file(context: Context) = File(context.cacheDir, "athlete3d.bin")

    /** An update can change the parts or the painting. */
    private fun name(context: Context, look: String) =
        "${context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime} $look".toByteArray()

    /** Null when there is none for this look. */
    @Synchronized
    fun read(context: Context, look: String): Kept? = runCatching {
        val file = file(context)
        if (!file.exists()) return null
        RandomAccessFile(file, "r").use { f ->
            val b = f.channel.map(FileChannel.MapMode.READ_ONLY, 0, f.length())
            if (b.getInt() != FORMAT || !bytes(b).contentEquals(name(context, look))) return null
            val glb = bytes(b)
            val pictures = List(b.getInt()) { picture(b) }
            Kept(glb, pictures[0], pictures[1], pictures.getOrNull(2))
        }
    }.onFailure { Log.w("Avatar3D", "The kept athlete can't be read", it) }.getOrNull()

    @Synchronized
    fun write(context: Context, look: String, kept: Kept) {
        val file = file(context)
        val new = File(file.path + ".new")
        runCatching {
            val name = name(context, look)
            val pictures = listOfNotNull(kept.body, kept.face, kept.crop)
            val size = 4L + 4 + name.size + 4 + kept.glb.size + 4 + pictures.sumOf { 12L + it.byteCount }
            new.delete()
            RandomAccessFile(new, "rw").use { f ->
                val b = f.channel.map(FileChannel.MapMode.READ_WRITE, 0, size)
                b.putInt(FORMAT)
                for (part in listOf(name, kept.glb)) b.putInt(part.size).put(part)
                b.putInt(pictures.size)
                for (p in pictures) {
                    b.putInt(p.width).putInt(p.height).putInt(if (p.isPremultiplied) 1 else 0)
                    p.copyPixelsToBuffer(part(b, p.byteCount))
                }
                b.force()
            }
            // The old file stays whole until the new one is.
            check(new.renameTo(file)) { "The file can't be replaced" }
        }.onFailure {
            new.delete()
            Log.w("Avatar3D", "The athlete can't be kept", it)
        }
    }

    /** Whether the athlete on the phone already has this look. */
    @Synchronized
    fun has(context: Context, look: String): Boolean = runCatching {
        RandomAccessFile(file(context), "r").use { f ->
            f.readInt() == FORMAT && name(context, look).let { n -> f.readInt() == n.size && ByteArray(n.size).also(f::readFully).contentEquals(n) }
        }
    }.getOrDefault(false)

    @Synchronized
    fun delete(context: Context) {
        file(context).delete()
    }

    private fun bytes(b: ByteBuffer) = ByteArray(b.getInt()).also { b.get(it) }

    private fun picture(b: ByteBuffer): Bitmap =
        Bitmap.createBitmap(b.getInt(), b.getInt(), Bitmap.Config.ARGB_8888).also {
            it.isPremultiplied = b.getInt() == 1
            it.copyPixelsFromBuffer(part(b, it.byteCount))
        }

    /** The next [size] bytes as a buffer of their own. */
    private fun part(b: ByteBuffer, size: Int): ByteBuffer {
        val part = b.slice().apply { limit(size) }
        b.position(b.position() + size)
        return part
    }
}
