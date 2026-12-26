import com.esf.calisthenics.core.domain.avatar.*
import com.esf.calisthenics.core.model.*
import java.io.File
import javax.imageio.ImageIO
import java.awt.image.BufferedImage
val A = "/tmp/mh/assets/"
fun pic(n: String) = ImageIO.read(File(A + n)).let { SkinPainter.Picture(it.width, it.height, it.getRGB(0, 0, it.width, it.height, null, 0, it.width)) }
fun main(a: Array<String>) {
    val out = a[0]; File(out).mkdirs()
    BufferedImage(512, 512, BufferedImage.TYPE_INT_ARGB).let { it.setRGB(0, 0, 512, 512, SkinPainter.strands(512), 0, 512); ImageIO.write(it, "png", File("$out/strands.png")) }
    val parts = mutableMapOf<Boolean, AthleteParts>()
    for (s in a.drop(1)) {
        val seed = s.trimStart('-').toInt(); val fem = s.startsWith("-"); val sex = if (fem) "female" else "male"
        val p = parts.getOrPut(fem) { AthleteParts(File(A + "parts_$sex.bin").readBytes()) }
        val l = LookEngine.random(seed, fem)
        val t0 = System.nanoTime(); val glb = AthleteAssembler(p).build(l, fem); val t1 = System.nanoTime()
        File("$out/$s.glb").writeBytes(glb)
        val tone = LookEngine.skins[l.skin]; val rgb = LookEngine.hairColors[l.hairColor]
        val hair = pic("hairmask_$sex.jpg"); val beard = pic("beardmask_$sex.jpg")
        val px = IntArray(1024 * 1024); SkinPainter.paint(0..1023, px, listOf("african", "asian", "caucasian").map { pic("skin_${it}_$sex.jpg") }, tone)
        SkinPainter.paintHair(1024, 0..1023, px, px, hair, beard, l, LookEngine.rootsRgb(l), LookEngine.beardRgb(l))
        val im = BufferedImage(1024, 1024, BufferedImage.TYPE_INT_RGB); im.setRGB(0, 0, 1024, 1024, px, 0, 1024); ImageIO.write(im, "png", File("$out/$s.png"))
        val fp = IntArray(1024 * 1024); val t2 = System.nanoTime()
        SkinPainter.paintFace(1024, 0..1023, fp, listOf("african", "asian", "caucasian").map { pic("face_${it}_$sex.jpg") }, pic("facemask_$sex.jpg"), tone, l, fem)
        SkinPainter.paintFaceHair(1024, 0..1023, fp, fp, hair, beard, l, LookEngine.rootsRgb(l), LookEngine.beardRgb(l))
        val t3 = System.nanoTime(); println("face ${(t3 - t2) / 1_000_000} ms")
        val fm = BufferedImage(1024, 1024, BufferedImage.TYPE_INT_RGB); fm.setRGB(0, 0, 1024, 1024, fp, 0, 1024); ImageIO.write(fm, "png", File("$out/$s.face.png"))
        File("$out/$s.txt").writeText("${l.hair.part}|brow${"%02d".format(l.brows)}|${if (fem) "lash02" else "lash01"}|${l.eyes.file}|${LookEngine.hairRgb(l)}|${LookEngine.beardRgb(l)}")
        println("$s ${glb.size / 1024} KB ${(t1 - t0) / 1_000_000} ms $l")
    }
}
