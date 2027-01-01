package com.remote.ledger

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/** Sending text and files to other apps. */
object Share {
    private val WHATSAPP = listOf("com.whatsapp", "com.whatsapp.w4b")

    /** An empty folder for the next file to send: what was shared before is not left lying around. */
    fun newFile(ctx: Context, name: String): File =
        File(File(ctx.cacheDir, "export").apply { deleteRecursively(); mkdirs() }, name)

    fun file(a: Activity, file: File, mime: String, title: String) {
        val uri = FileProvider.getUriForFile(a, "${a.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).setType(mime)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, file.name)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        a.startActivity(Intent.createChooser(send, title))
    }

    /** Opens WhatsApp with the text ready; the user picks the contact and sends it. */
    fun whatsApp(a: Activity, text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        val installed = WHATSAPP.filter { a.packageManager.getLaunchIntentForPackage(it) != null }
        // Both WhatsApp and WhatsApp Business, or none: let the user choose.
        if (installed.size == 1) a.startActivity(send.setPackage(installed[0]))
        else a.startActivity(Intent.createChooser(send, "صيفط التذكير"))
    }
}
