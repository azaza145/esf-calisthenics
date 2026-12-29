package com.esf.calisthenics.core.data

import com.esf.calisthenics.core.data.ProgressBackup.Opened
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.AthletePhoto
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.ProEntitlement
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class V34ProgressSafeTest {
    private val dir: File = Files.createTempDirectory("esf").toFile()
    private val file = File(dir, "athlete.json")
    private val anna = Athlete("1", "Anna", rating = 1234, totalXp = 5000)

    @Test fun `a damaged file is replaced by the save before it`() = runTest {
        FileAthleteRepository(dir).run { save(anna); save(anna.copy(rating = 1300)) }
        for (broken in listOf("", "{\"id\":\"1\",\"na", "\u0000\u0000\u0000")) {
            file.writeText(broken)
            assertEquals(1234, FileAthleteRepository(dir).current()!!.rating)
            assertEquals("put back in its place", 1234, FileAthleteRepository(dir).current()!!.rating)
        }
        assertTrue(File(dir, "athlete.json.damaged").exists())
    }

    @Test fun `closed between the two moves of a save, the spare copy is used`() = runTest {
        FileAthleteRepository(dir).save(anna)
        assertTrue(file.renameTo(File(dir, "athlete.json.bak")))
        val repo = FileAthleteRepository(dir)
        assertEquals(anna, repo.current())
        repo.save(anna.copy(rating = 1400))
        assertEquals(1400, FileAthleteRepository(dir).current()!!.rating)
    }

    @Test fun `saving without reading first never puts a damaged file over the spare copy`() = runTest {
        FileAthleteRepository(dir).run { save(anna); save(anna.copy(rating = 1300)) }
        file.writeText("broken")
        FileAthleteRepository(dir).save(anna.copy(rating = 1500))
        file.writeText("broken again")
        assertEquals(1234, FileAthleteRepository(dir).current()!!.rating)
    }

    @Test fun `a damaged file without a spare copy is kept aside, not written over`() = runTest {
        file.writeText("broken")
        val repo = FileAthleteRepository(dir)
        assertNull(repo.current())
        repo.save(anna)
        assertEquals("broken", File(dir, "athlete.json.damaged").readText())
    }

    @Test fun `deleting leaves no copy behind`() = runTest {
        FileAthleteRepository(dir).run { save(anna); save(anna) }
        file.writeText("broken")
        FileAthleteRepository(dir).run { current(); delete(); assertNull(current()) }
        assertEquals(emptyList<String>(), dir.list()!!.toList())
        assertNull(FileAthleteRepository(dir).current())
    }

    // --- the backup file ----------------------------------------------------------------------

    private val growth = GrowthState(gems = 40, pro = ProEntitlement("esf_pro", null), openDays = listOf(1, 2))
    private val password = "correct horse".toCharArray()
    private val sealed = ProgressBackup.seal(ProgressBackup.portable(anna.copy(photo = AthletePhoto(1, 10, 10)), growth, emptyList(), 77), password)

    @Test fun `a backup opens with its password and brings everything but Pro and the photo`() {
        val p = (ProgressBackup.open(sealed, password) as Opened.Ok).progress
        assertEquals(anna, p.athlete)
        assertEquals(growth.copy(pro = null), p.growth)
        assertEquals(77L, p.savedAtMillis)
    }

    @Test fun `nothing readable is in the file, and no two are alike`() {
        assertFalse(String(sealed, Charsets.ISO_8859_1).contains("Anna"))
        assertFalse(sealed.contentEquals(ProgressBackup.seal(Progress(anna), password)))
    }

    @Test fun `a wrong password, a changed byte or another file is refused`() {
        assertEquals(Opened.Locked, ProgressBackup.open(sealed, "correct hors3".toCharArray()))
        assertEquals(Opened.Locked, ProgressBackup.open(sealed, CharArray(0)))
        for (i in listOf(6, 25, 40, sealed.lastIndex)) {
            val changed = sealed.copyOf().also { it[i] = (it[i] + 1).toByte() }
            assertEquals("byte $i", Opened.Locked, ProgressBackup.open(changed, password))
        }
        assertEquals(Opened.Locked, ProgressBackup.open(sealed.copyOf(sealed.size - 5), password))
        assertEquals(Opened.NotABackup, ProgressBackup.open("a photo, or anything else at all, long enough".toByteArray(), password))
        assertEquals(Opened.NotABackup, ProgressBackup.open(ByteArray(0), password))
        assertEquals(Opened.Newer, ProgressBackup.open(sealed.copyOf().also { it[4] = 2 }, password))
    }

    @Test fun `reading stops at the limit`() = with(ProgressBackup) {
        assertEquals(10, ByteArray(10).inputStream().readAtMost(10)!!.size)
        assertNull(ByteArray(11).inputStream().readAtMost(10))
    }
}
