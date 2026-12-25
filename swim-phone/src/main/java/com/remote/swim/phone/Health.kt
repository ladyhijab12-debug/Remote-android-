package com.remote.swim.phone

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.meters
import com.remote.swim.core.SwimResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant

/** Health Connect of this phone, null when it cannot be used. The tests put another one here. */
var healthClient: (Context) -> HealthConnectClient? = {
    if (HealthConnectClient.getSdkStatus(it) == HealthConnectClient.SDK_AVAILABLE) HealthConnectClient.getOrCreate(it) else null
}

/**
 * Takes the swims to Health Connect, where Samsung Health reads them. Samsung keeps the direct way for its partners.
 * Only what the watch measured goes out: name, time and metres. Nothing is read.
 */
class Health(context: Context) {
    private val app = context.applicationContext
    private val store = Store(app)

    suspend fun linked() = store.health && allowed()

    suspend fun allowed() = attempt { healthClient(app)?.permissionController?.getGrantedPermissions() }.orEmpty().containsAll(PERMISSIONS)

    /**
     * The wish of the user; the permission is the other half. Everything goes again, because the phone may be another one
     * by now. What Health Connect has already stays single.
     */
    suspend fun link() {
        lock.withLock {
            store.health = true
            store.sent = store.sent.filterNot(store::has).toSet()
        }
        sync()
    }

    /** Sends the swims that are not there yet and removes the ones that were deleted here. */
    suspend fun sync() = lock.withLock {
        if (!linked()) return
        val client = healthClient(app) ?: return
        store.results().filter { it.waits() }.forEach { swim ->
            attempt { client.insertRecords(swim.records()) }?.let { store.sent += swim.id }
        }
        store.sent.filterNot(store::has).forEach { id ->
            attempt {
                client.deleteRecords(ExerciseSessionRecord::class, emptyList(), listOf(SWIM + id))
                client.deleteRecords(DistanceRecord::class, emptyList(), listOf(DISTANCE + id))
            }?.let { store.sent -= id }
        }
    }

    private fun SwimResult.waits() = id !in store.sent && distance > 0 && durationMs > 0

    /** How many swims have arrived, and how many still wait. */
    fun progress(): String {
        val results = store.results()
        val arrived = results.count { it.id in store.sent }
        val waiting = results.count { it.waits() }
        return listOfNotNull(
            "مشات ${sessions(arrived)}".takeIf { arrived > 0 },
            "فالانتظار: ${sessions(waiting)}".takeIf { waiting > 0 },
        ).joinToString(" · ").ifEmpty { "الحصة الجاية غادي تمشي بوحدها" }
    }

    /** Whether Samsung Health may read the swims. Before Android 14 nobody can tell. */
    fun samsungReads(): Boolean? =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) null
        else app.packageManager.checkPermission(HealthPermission.getReadPermission(ExerciseSessionRecord::class), SAMSUNG) == PackageManager.PERMISSION_GRANTED

    private fun SwimResult.records() = Instant.ofEpochMilli(startedAt).let { start ->
        val end = start.plusMillis(durationMs)
        val startOffset = zone.rules.getOffset(start)
        val endOffset = zone.rules.getOffset(end)
        fun metadata(kind: String) = Metadata.activelyRecorded(Device(type = Device.TYPE_WATCH), clientRecordId = kind + id)
        listOf(
            ExerciseSessionRecord(
                start, startOffset, end, endOffset, metadata(SWIM),
                exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, title = name,
            ),
            DistanceRecord(start, startOffset, end, endOffset, distance.meters, metadata(DISTANCE)),
        )
    }

    /** Null when Health Connect is busy, updating or refuses. The next time tries again. */
    private suspend fun <T> attempt(action: suspend () -> T): T? = try {
        action()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    companion object {
        val PERMISSIONS = setOf(
            HealthPermission.getWritePermission(ExerciseSessionRecord::class),
            HealthPermission.getWritePermission(DistanceRecord::class),
        )
        const val SAMSUNG = "com.sec.android.app.shealth"
        private const val SWIM = "swim-"
        private const val DISTANCE = "distance-"

        /** One at a time: the watch may bring a swim while the app is open. */
        private val lock = Mutex()
    }
}
