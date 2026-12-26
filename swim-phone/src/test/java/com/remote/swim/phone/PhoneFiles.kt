package com.remote.swim.phone

import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsProvider
import org.robolectric.Robolectric
import java.io.File
import java.nio.file.Files
import java.util.UUID

/** The files of a phone, the way Android shows them to an app that was let into one folder. */
class PhoneFiles : DocumentsProvider() {
    private val root = Files.createTempDirectory("phone").toFile()

    /** Runs before a folder is shown. */
    var busy = {}

    fun folder(path: String) = File(root, path).apply { mkdirs() }
    fun tree(folder: File): Uri = DocumentsContract.buildTreeDocumentUri(AUTHORITY, id(folder))

    private fun id(file: File) = "primary:" + file.relativeTo(root).path
    private fun file(id: String) = File(root, id.removePrefix("primary:"))

    private fun rows(columns: Array<String>, files: List<File>) = MatrixCursor(columns).apply {
        for (file in files) newRow()
            .add(Document.COLUMN_DOCUMENT_ID, id(file))
            .add(Document.COLUMN_DISPLAY_NAME, file.name)
            .add(Document.COLUMN_MIME_TYPE, if (file.isDirectory) Document.MIME_TYPE_DIR else "application/octet-stream")
    }

    override fun onCreate() = true
    override fun queryRoots(projection: Array<String>?): Cursor = MatrixCursor(emptyArray())
    override fun queryDocument(id: String, projection: Array<String>): Cursor = rows(projection, listOf(file(id)))
    override fun queryChildDocuments(parent: String, projection: Array<String>, sortOrder: String?): Cursor {
        busy()
        return rows(projection, file(parent).listFiles()!!.toList())
    }
    override fun isChildDocument(parent: String, id: String) = file(id).startsWith(file(parent))
    override fun openDocument(id: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor =
        ParcelFileDescriptor.open(file(id), ParcelFileDescriptor.MODE_READ_ONLY)

    companion object {
        private const val AUTHORITY = "com.android.externalstorage.documents"

        fun start(): PhoneFiles = Robolectric.buildContentProvider(PhoneFiles::class.java).create(ProviderInfo().apply {
            authority = AUTHORITY
            exported = true
            grantUriPermissions = true
            readPermission = "android.permission.MANAGE_DOCUMENTS"
            writePermission = readPermission
        }).get()
    }
}

/** A folder such as Samsung Health makes it: one table with all exercises, and small files for what does not fit in there. */
class Export(parent: File, stamp: String) {
    val folder = File(parent, "samsunghealth_me_$stamp").apply { mkdirs() }
    private val table = File(folder, "com.samsung.shealth.exercise.$stamp.csv")

    init {
        table.writeText("com.samsung.shealth.exercise,6307003,17\n${COLUMNS.joinToString(",")}\n")
        // The names of these begin the same.
        for (other in listOf("recovery_heart_rate", "weather"))
            File(folder, "com.samsung.shealth.exercise.$other.$stamp.csv").writeText("com.samsung.shealth.exercise.$other,1,1\nstart_time\n")
    }

    /** One exercise. The line ends with a comma, but the one with the names does not. */
    fun line(type: Int, start: String, minutes: Int, vararg more: Pair<String, String>) {
        val cells = mapOf("exercise_type" to "$type", "start_time" to start, "duration" to "${minutes * 60_000}", "time_offset" to "UTC+0100") + more
        table.appendText(COLUMNS.joinToString(",", postfix = ",\n") { cells[it.substringAfterLast('.')].orEmpty() })
    }

    /** A swim in a pool, as the watch leaves it: the table has no metres, they are with the lengths. */
    fun pool(start: String, minutes: Int, metres: Int) {
        val file = "${UUID.randomUUID()}.com.samsung.health.exercise.additional.json"
        line(SWIMMING, start, minutes, "additional" to file)
        File(folder, "jsons/com.samsung.shealth.exercise/${file.first()}").apply { mkdirs() }.resolve(file).writeText(
            """{"lengths":[{"duration":31924,"interval":1,"resting_time":0,"stroke_count":17,"stroke_type":"Freestyle"}],""" +
                """"pool_length":25,"pool_length_unit":"meter","total_distance":$metres.0,"total_duration":${minutes * 60_000}}""",
        )
    }

    companion object {
        const val SWIMMING = 14001
        const val WALKING = 1001

        /** The columns of a file from 2024. */
        private val COLUMNS = (
            "live_data_internal mission_value race_target subset_data start_longitude routine_datauuid total_calorie completion_status " +
                "pace_info_id activity_type pace_live_data sensing_status source_type mission_type ftp tracking_status program_id title " +
                "reward_status heart_rate_sample_count start_latitude mission_extra_value program_schedule_id heart_rate_deviceuuid " +
                "location_data_internal custom_id additional_internal"
            ).split(" ") + (
            "duration additional create_sh_ver mean_caloricburn_rate location_data start_time exercise_type custom max_altitude " +
                "incline_distance mean_heart_rate count_type mean_rpm min_altitude modify_sh_ver max_heart_rate update_time create_time " +
                "client_data_id max_power max_speed mean_cadence min_heart_rate client_data_ver count distance max_caloricburn_rate calorie " +
                "max_cadence decline_distance vo2_max time_offset deviceuuid max_rpm comment live_data mean_power mean_speed pkg_name " +
                "altitude_gain altitude_loss exercise_custom_type auxiliary_devices end_time datauuid sweat_loss"
            ).split(" ").map { "com.samsung.health.exercise.$it" }
    }
}
