package com.remote.ledger

import android.accounts.Account
import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** What the sync needs from Drive (replaced by a fake one in tests). */
interface DriveApi {
    fun findFolders(name: String): List<GoogleDrive.DriveFile>
    fun filesIn(folderId: String): List<GoogleDrive.DriveFile>
    fun findByName(name: String): List<GoogleDrive.DriveFile>
    fun download(id: String): String
    fun create(name: String, text: String): String
    fun update(id: String, text: String)
}

/**
 * The user's Google Drive, reached with their Google account (chosen once in the app).
 * - drive.file: create and update the app's own backup file.
 * - drive.readonly: read the notes Claude puts in the "حساباتي - من Claude" folder.
 * All network calls block: call them from a background thread.
 */
object GoogleDrive {
    /** The real Drive, with an access token. */
    class Session(private val token: String) : DriveApi {
        override fun findFolders(name: String) = GoogleDrive.findFolders(token, name)
        override fun filesIn(folderId: String) = GoogleDrive.filesIn(token, folderId)
        override fun findByName(name: String) = GoogleDrive.findByName(token, name)
        override fun download(id: String) = GoogleDrive.download(token, id)
        override fun create(name: String, text: String) = GoogleDrive.create(token, name, text)
        override fun update(id: String, text: String) = GoogleDrive.update(token, id, text)
    }

    private val SCOPES = listOf(
        Scope("https://www.googleapis.com/auth/drive.file"),
        Scope("https://www.googleapis.com/auth/drive.readonly"),
    )

    // Only files the user owns: anyone can share a folder with the same name into this Drive,
    // and its lines would otherwise be imported into the accounts.
    private const val MINE = "trashed=false and 'me' in owners"

    class HttpError(val code: Int, message: String) : IOException(message)

    /** Thrown when Google needs the user to choose the account / allow access again. */
    class NeedsSignIn : IOException("خاص تدخل بحساب Google عاود")

    fun request(email: String?): AuthorizationRequest = AuthorizationRequest.builder()
        .setRequestedScopes(SCOPES)
        .apply { if (email != null) setAccount(Account(email, "com.google")) }
        .build()

    /** Access token without showing anything (background). */
    fun silentToken(ctx: Context, email: String): String {
        val r: AuthorizationResult = Tasks.await(Identity.getAuthorizationClient(ctx).authorize(request(email)))
        if (r.hasResolution()) throw NeedsSignIn()
        return r.accessToken ?: throw NeedsSignIn()
    }

    private fun open(token: String, url: String, method: String = "GET"): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 30_000
            setRequestProperty("Authorization", "Bearer $token")
            if (method == "PATCH") {
                requestMethod = "POST"
                setRequestProperty("X-HTTP-Method-Override", "PATCH")
            } else {
                requestMethod = method
            }
        }

    private fun HttpURLConnection.body(): String {
        val code = responseCode
        val stream = if (code in 200..299) inputStream else errorStream
        val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
        if (code !in 200..299) throw HttpError(code, "Google Drive: $code ${text.take(200)}")
        return text
    }

    private fun HttpURLConnection.send(contentType: String, bytes: ByteArray) {
        doOutput = true
        setRequestProperty("Content-Type", contentType)
        outputStream.use { it.write(bytes) }
    }

    private fun q(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun quote(s: String) = "'" + s.replace("\\", "\\\\").replace("'", "\\'") + "'"

    fun email(token: String): String =
        JSONObject(open(token, "https://www.googleapis.com/drive/v3/about?fields=user(emailAddress)").body())
            .getJSONObject("user").getString("emailAddress")

    data class DriveFile(val id: String, val name: String, val modifiedTime: String)

    fun list(token: String, query: String): List<DriveFile> {
        val out = mutableListOf<DriveFile>()
        var page: String? = null
        do {
            val url = "https://www.googleapis.com/drive/v3/files?pageSize=200&orderBy=createdTime" +
                "&fields=nextPageToken,files(id,name,modifiedTime)&q=${q(query)}" +
                (page?.let { "&pageToken=${q(it)}" } ?: "")
            val json = JSONObject(open(token, url).body())
            val files = json.optJSONArray("files")
            for (i in 0 until (files?.length() ?: 0)) {
                val f = files!!.getJSONObject(i)
                out += DriveFile(f.getString("id"), f.optString("name"), f.optString("modifiedTime"))
            }
            page = json.optString("nextPageToken").ifEmpty { null }
        } while (page != null)
        return out
    }

    fun findFolders(token: String, name: String) =
        list(token, "mimeType='application/vnd.google-apps.folder' and name=${quote(name)} and $MINE")

    fun filesIn(token: String, folderId: String) =
        list(token, "${quote(folderId)} in parents and $MINE and mimeType!='application/vnd.google-apps.folder'")

    fun findByName(token: String, name: String) = list(token, "name=${quote(name)} and $MINE")

    fun download(token: String, id: String): String =
        open(token, "https://www.googleapis.com/drive/v3/files/$id?alt=media").body()

    /** Creates a text file in My Drive; returns its id. */
    fun create(token: String, name: String, text: String): String {
        val boundary = "hisabati${System.nanoTime()}"
        val meta = JSONObject().put("name", name).put("mimeType", "text/plain").toString()
        val body = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n" +
            "--$boundary\r\nContent-Type: text/plain; charset=UTF-8\r\n\r\n$text\r\n--$boundary--"
        val c = open(token, "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id", "POST")
        c.send("multipart/related; boundary=$boundary", body.toByteArray(Charsets.UTF_8))
        return JSONObject(c.body()).getString("id")
    }

    /** Replaces the content of a file the app created. */
    fun update(token: String, id: String, text: String) {
        val c = open(token, "https://www.googleapis.com/upload/drive/v3/files/$id?uploadType=media", "PATCH")
        c.send("text/plain; charset=UTF-8", text.toByteArray(Charsets.UTF_8))
        c.body()
    }
}
