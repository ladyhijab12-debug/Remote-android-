package com.remote.swim.phone

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.remote.swim.core.RepResult
import com.remote.swim.core.SwimResult
import org.json.JSONObject
import java.io.BufferedReader
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.math.roundToInt

/**
 * The folder that Samsung Health makes with "Download personal data". One table there has a line for every exercise.
 * The metres of a swim are in that line or, for a pool, in a small file with its lengths.
 */
class SamsungFolder(private val resolver: ContentResolver, private val tree: Uri) {
    private class Entry(val id: String, val isFolder: Boolean)
    private class Export(val table: String, val files: Map<String, Entry>)

    /** Oldest first; null when the table is not there. Only the lines and files of swims are read. */
    fun swims(): List<SwimResult>? {
        val export = exports(DocumentsContract.getTreeDocumentId(tree), depth = 2).maxByOrNull { it.table } ?: return null
        val details = export.files.open("jsons").open(EXERCISE)
        // They are sorted into folders by the first letter of their name.
        val sorted = mutableMapOf<String, Map<String, Entry>>()
        fun metres(file: String) = sorted.getOrPut(file.take(1)) { details.open(file.take(1)) }[file]
            ?.let { runCatching { JSONObject(read(it).use(BufferedReader::readText)).getDouble("total_distance") }.getOrNull() } ?: 0.0

        val swims = lines(export.files.getValue(export.table)).mapNotNull { cells ->
            // The table has the time of Greenwich, and says in another column how late it was there.
            val start = runCatching { LocalDateTime.parse(cells.getValue("start_time").replace(' ', 'T')).toInstant(ZoneOffset.UTC) }.getOrNull()
            val distance = cells.number("distance").takeIf { it > 0 } ?: metres(cells["additional"].orEmpty())
            val time = cells.number("duration").toLong()
            start?.let { olderSwim(it.toEpochMilli(), distance.roundToInt(), time) }
        }
        // Two devices may have the same swim: the one with the metres counts.
        val kept = mutableListOf<SwimResult>()
        for (swim in swims.sortedByDescending { it.distance })
            if ((swim.distance > 0 || swim.durationMs >= NO_MISTAKE) && kept.none(swim::overlaps)) kept += swim
        return kept.sortedBy { it.startedAt }
    }

    /** The user may have picked the folder itself or one around it, and there may be several from other days. */
    private fun exports(folder: String, depth: Int): List<Export> {
        val files = inside(folder)
        val table = files.keys.filter(TABLE::matches).maxOrNull()
        return when {
            table != null -> listOf(Export(table, files))
            depth > 0 -> files.values.filter { it.isFolder }.flatMap { exports(it.id, depth - 1) }
            else -> emptyList()
        }
    }

    /** The lines with a swim, by the names of the columns. */
    private fun lines(table: Entry): List<Map<String, String>> = read(table).useLines { all ->
        val lines = all.dropWhile { TYPE !in it }.map { it.withPlainDigits() }.iterator()
        if (!lines.hasNext()) return emptyList()
        val names = lines.next().cells().map { it.substringAfterLast('.') }
        lines.asSequence().filter { SWIMMING in it }.map { names.zip(it.cells()).toMap() }.filter { it[TYPE] == SWIMMING }.toList()
    }

    private fun read(file: Entry) = resolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, file.id))!!.bufferedReader()

    private fun Map<String, Entry>.open(name: String) = get(name)?.let { inside(it.id) }.orEmpty()

    private fun inside(folder: String): Map<String, Entry> =
        resolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, folder), COLUMNS, null, null)?.use { files ->
            generateSequence { files.takeIf { it.moveToNext() } }
                .associate { it.getString(0) to Entry(it.getString(1), it.getString(2) == Document.MIME_TYPE_DIR) }
        }.orEmpty()

    private companion object {
        const val EXERCISE = "com.samsung.shealth.exercise"
        val TABLE = Regex("${Regex.escape(EXERCISE)}\\.\\d+\\.csv")
        const val TYPE = "exercise_type"
        const val SWIMMING = "14001"

        /** A shorter one without any metres was a wrong tap. */
        const val NO_MISTAKE = 5 * 60_000L
        val COLUMNS = arrayOf(Document.COLUMN_DISPLAY_NAME, Document.COLUMN_DOCUMENT_ID, Document.COLUMN_MIME_TYPE)
    }
}

/** A swim of which only this much is known. */
fun olderSwim(start: Long, metres: Int, time: Long) =
    SwimResult(start, "Samsung Health", 0, time, 0, 0, listOf(RepResult("", metres, 0, time, 0, 0)))

/** Whether they were swum at the same time, and so are one and the same. */
fun SwimResult.overlaps(other: SwimResult) =
    startedAt <= other.startedAt + other.durationMs && other.startedAt <= startedAt + durationMs

private fun Map<String, String>.number(name: String) = get(name)?.toDoubleOrNull() ?: 0.0

/** A phone in Arabic may write ٠ to ٩. */
private fun String.withPlainDigits() = map { if (it in '٠'..'٩') '0' + (it - '٠') else it }.joinToString("")

/** A comma between quotes belongs to the cell. */
private fun String.cells(): List<String> {
    val cells = mutableListOf(StringBuilder())
    var quoted = false
    for (c in this) when {
        c == '"' -> quoted = !quoted
        c == ',' && !quoted -> cells += StringBuilder()
        else -> cells.last().append(c)
    }
    return cells.map { it.toString() }
}
