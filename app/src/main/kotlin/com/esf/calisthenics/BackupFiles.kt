package com.esf.calisthenics

import android.content.Context
import android.net.Uri
import com.esf.calisthenics.core.data.Progress
import com.esf.calisthenics.core.data.ProgressBackup
import com.esf.calisthenics.core.data.ProgressBackup.readAtMost
import com.esf.calisthenics.core.model.Draft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The way of a backup file between the app and the place the athlete chooses. Android can close the app while the file
 * picker is open, so the locked file waits in the cache: the password is never kept, and the file is no use without it.
 */
class BackupFiles(private val context: Context, private val c: AppContainer) {
    private val folder = File(context.cacheDir, "backup")
    private val outgoing = File(folder, "outgoing")
    private val incoming = File(folder, "incoming")

    /** Locks the progress as it is now, before the athlete says where to put it. False without an athlete. */
    suspend fun prepare(password: CharArray): Boolean = withContext(Dispatchers.Default) {
        val athlete = c.athleteRepo.current() ?: return@withContext false
        val progress = ProgressBackup.portable(athlete, c.growth.current(), c.rivalRepo.current(), c.clock.nowMillis())
        folder.mkdirs()
        outgoing.writeBytes(ProgressBackup.seal(progress, password))
        true
    }

    /** Writes it there and reads it back: a backup that can't be read is worse than none. */
    suspend fun saveTo(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val sealed = outgoing.readBytes()
            // "wt": a longer file that was there before leaves nothing behind its end.
            context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(sealed) }
            check(context.contentResolver.openInputStream(uri)!!.use { it.readAtMost(ProgressBackup.MAX_FILE) }!!.contentEquals(sealed))
            outgoing.delete()
        }.isSuccess
    }

    /** Copies the chosen file, so that it can be opened after the password. False when it can't be read or is far too big. */
    suspend fun take(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readAtMost(ProgressBackup.MAX_FILE) }!!
            folder.mkdirs()
            incoming.writeBytes(bytes)
        }.isSuccess
    }

    suspend fun open(password: CharArray): ProgressBackup.Opened = withContext(Dispatchers.Default) {
        runCatching { ProgressBackup.open(incoming.readBytes(), password) }.getOrDefault(ProgressBackup.Opened.NotABackup)
    }

    /**
     * The progress in the backup takes the place of the one on this phone. The athlete comes last: closed before that, the
     * app still has its old athlete and the backup can be opened again. What belongs to this phone stays: Pro and the photo.
     */
    suspend fun bringBack(p: Progress) {
        val here = c.athleteRepo.current()
        c.sessions.clear()
        c.drafts.update { Draft() }
        if (p.rivals.isNotEmpty()) c.rivalRepo.save(p.rivals)
        c.growth.update { p.growth.copy(pro = it.pro) }
        c.athleteRepo.save(p.athlete.copy(photo = here?.photo))
        c.money.refresh()
        clear()
    }

    suspend fun clear() = withContext(Dispatchers.IO) { folder.deleteRecursively(); Unit }
}
