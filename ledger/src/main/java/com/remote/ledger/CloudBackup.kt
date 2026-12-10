package com.remote.ledger

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.remote.ledger.core.NoteParser
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Keeps a copy of every operation in one file in the cloud (Google Drive of the Gmail account,
 * or any storage the phone's file picker offers). The file is chosen once; after that it is
 * rewritten a few seconds after each change. The file uses the import format, so restoring
 * is just importing it.
 */
object CloudBackup {
    private const val PREFS = "cloud"
    private const val KEY_URI = "uri"
    private const val KEY_NAME = "name"
    private const val KEY_LAST_OK = "last_ok"
    private const val KEY_ERROR = "error"

    private val executor = Executors.newSingleThreadScheduledExecutor()
    private var pending: ScheduledFuture<*>? = null
    private val main = Handler(Looper.getMainLooper())

    /** Called on the main thread after each save attempt, so the home screen can update. */
    var onStatusChanged: (() -> Unit)? = null

    data class Status(val linked: Boolean, val fileName: String, val lastOk: Long, val error: String?)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun status(ctx: Context): Status {
        val p = prefs(ctx)
        return Status(
            linked = p.getString(KEY_URI, null) != null,
            fileName = p.getString(KEY_NAME, "") ?: "",
            lastOk = p.getLong(KEY_LAST_OK, 0),
            error = p.getString(KEY_ERROR, null),
        )
    }

    fun linkedUri(ctx: Context): Uri? = prefs(ctx).getString(KEY_URI, null)?.let(Uri::parse)

    /** Remembers [uri] (picked with CreateDocument or OpenDocument) and keeps access to it after restarts. */
    fun link(ctx: Context, uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            ctx.contentResolver.takePersistableUriPermission(uri, flags)
        } catch (_: SecurityException) {
            // Some providers grant access only for this session; saving still works until restart.
        }
        val name = ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "hisabati.txt"
        prefs(ctx).edit().putString(KEY_URI, uri.toString()).putString(KEY_NAME, name).remove(KEY_ERROR).apply()
    }

    fun unlink(ctx: Context) {
        linkedUri(ctx)?.let { uri ->
            try {
                ctx.contentResolver.releasePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            } catch (_: SecurityException) {}
        }
        prefs(ctx).edit().clear().apply()
    }

    /** Saves a few seconds from now; several changes in a row make one upload. */
    fun requestSave(ctx: Context, delaySeconds: Long = 3) {
        val app = ctx.applicationContext
        if (DriveSync.isSignedIn(app)) return DriveSync.requestSync(app, delaySeconds)
        if (linkedUri(app) == null) return
        synchronized(this) {
            pending?.cancel(false)
            pending = executor.schedule(Runnable { saveNow(app) }, delaySeconds, TimeUnit.SECONDS)
        }
    }

    /** Writes the whole ledger to the linked file. Runs on the background thread. */
    private fun saveNow(ctx: Context) {
        val uri = linkedUri(ctx) ?: return
        val p = prefs(ctx)
        try {
            val text = NoteParser.format(LedgerDb.get(ctx).all().reversed())
            val bytes = text.toByteArray(Charsets.UTF_8)
            val out = try {
                ctx.contentResolver.openOutputStream(uri, "wt")
            } catch (_: Exception) {
                ctx.contentResolver.openOutputStream(uri, "w")
            } ?: throw IllegalStateException("ما قدرتش نفتح الملف")
            out.use { it.write(bytes) }
            p.edit().putLong(KEY_LAST_OK, System.currentTimeMillis()).remove(KEY_ERROR).apply()
        } catch (e: Exception) {
            p.edit().putString(KEY_ERROR, e.message ?: e.javaClass.simpleName).apply()
        }
        main.post { onStatusChanged?.invoke() }
    }
}
