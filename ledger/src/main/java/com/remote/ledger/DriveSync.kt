package com.remote.ledger

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.remote.ledger.core.NoteParser
import java.time.LocalDate
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Two-way sync with the Google Drive of the signed-in account:
 * - pulls the notes Claude saves in the "حساباتي - من Claude" folder (each file once,
 *   again only if it changed; lines already in the app are skipped anyway);
 * - pushes every operation to one backup file, "حساباتي - نسخة احتياطية.txt".
 * On first sign-in the backup is read back, so a new phone gets everything.
 */
object DriveSync {
    const val CLAUDE_FOLDER = "حساباتي - من Claude"
    const val BACKUP_NAME = "حساباتي - نسخة احتياطية.txt"

    private const val PREFS = "drive"
    private const val KEY_EMAIL = "email"
    private const val KEY_BACKUP_ID = "backup_id"
    private const val KEY_SEEN = "seen"          // "fileId@modifiedTime" of Claude files already imported
    private const val KEY_LAST_OK = "last_ok"
    private const val KEY_ERROR = "error"
    private const val KEY_LAST_PULLED = "last_pulled"

    private val executor = Executors.newSingleThreadScheduledExecutor()
    private var pending: ScheduledFuture<*>? = null
    private val main = Handler(Looper.getMainLooper())

    /** Called on the main thread after each sync: (operations added from Claude). */
    var onSynced: ((Int) -> Unit)? = null

    data class Status(val email: String?, val lastOk: Long, val error: String?, val lastPulled: Int)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun status(ctx: Context) = prefs(ctx).let {
        Status(it.getString(KEY_EMAIL, null), it.getLong(KEY_LAST_OK, 0), it.getString(KEY_ERROR, null),
            it.getInt(KEY_LAST_PULLED, 0))
    }

    fun isSignedIn(ctx: Context) = prefs(ctx).getString(KEY_EMAIL, null) != null

    /**
     * After the user picked the account and allowed access ([token] from that result):
     * remember the account, bring back the old backup if there is one, then sync.
     */
    fun signedIn(ctx: Context, token: String) {
        val app = ctx.applicationContext
        executor.execute {
            try {
                val email = GoogleDrive.email(token)
                prefs(app).edit().clear().putString(KEY_EMAIL, email).apply()
                GoogleDrive.findByName(token, BACKUP_NAME).firstOrNull()?.let { backup ->
                    prefs(app).edit().putString(KEY_BACKUP_ID, backup.id).apply()
                    val r = NoteParser.parse(GoogleDrive.download(token, backup.id), LocalDate.now())
                    LedgerDb.get(app).import(r.entries, notify = false)
                }
                runSync(app, token)
            } catch (e: Exception) {
                fail(app, e)
            }
        }
    }

    fun signOut(ctx: Context) {
        prefs(ctx).edit().clear().apply()
    }

    /** Syncs a little later; several changes in a row make one sync. */
    fun requestSync(ctx: Context, delaySeconds: Long = 3) {
        val app = ctx.applicationContext
        if (!isSignedIn(app)) return
        synchronized(this) {
            pending?.cancel(false)
            pending = executor.schedule(Runnable {
                val email = prefs(app).getString(KEY_EMAIL, null) ?: return@Runnable
                try {
                    runSync(app, GoogleDrive.silentToken(app, email))
                } catch (e: Exception) {
                    fail(app, e)
                }
            }, delaySeconds, TimeUnit.SECONDS)
        }
    }

    private fun runSync(app: Context, token: String) {
        val p = prefs(app)
        val db = LedgerDb.get(app)

        // 1. Notes from Claude.
        var added = 0
        val seen = p.getStringSet(KEY_SEEN, emptySet())!!.toMutableSet()
        for (folder in GoogleDrive.findFolders(token, CLAUDE_FOLDER)) {
            for (f in GoogleDrive.filesIn(token, folder.id)) {
                val mark = "${f.id}@${f.modifiedTime}"
                if (mark in seen) continue
                val r = NoteParser.parse(GoogleDrive.download(token, f.id), LocalDate.now())
                added += db.import(r.entries, notify = false).first
                seen += mark
            }
        }

        // 2. Backup of everything.
        val text = NoteParser.format(db.all().reversed())
        val id = p.getString(KEY_BACKUP_ID, null)
        val newId = try {
            if (id != null) { GoogleDrive.update(token, id, text); id } else GoogleDrive.create(token, BACKUP_NAME, text)
        } catch (e: GoogleDrive.HttpError) {
            if (e.code == 404) GoogleDrive.create(token, BACKUP_NAME, text) else throw e
        }

        p.edit().putStringSet(KEY_SEEN, seen).putString(KEY_BACKUP_ID, newId)
            .putLong(KEY_LAST_OK, System.currentTimeMillis()).putInt(KEY_LAST_PULLED, added)
            .remove(KEY_ERROR).apply()
        main.post { onSynced?.invoke(added) }
    }

    private fun fail(app: Context, e: Exception) {
        val msg = when (e) {
            is GoogleDrive.NeedsSignIn -> e.message
            is java.net.UnknownHostException, is java.net.SocketTimeoutException -> "ما كاينش الأنترنيت"
            else -> (e.cause ?: e).message ?: e.javaClass.simpleName
        }
        prefs(app).edit().putString(KEY_ERROR, msg).apply()
        main.post { onSynced?.invoke(0) }
    }
}
