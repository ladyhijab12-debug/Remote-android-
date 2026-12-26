package com.remote.swim.phone

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.WindowManager
import android.widget.Toast
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.remote.swim.core.Month
import com.remote.swim.core.MonthPlan
import com.remote.swim.core.SwimPlan
import com.remote.swim.core.SwimResult
import com.remote.swim.core.Sync
import com.remote.swim.core.Total
import org.json.JSONObject
import java.io.File
import java.time.DayOfWeek

/** The plan and all results on the phone, plus the exchange with the watch. */
class Store(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("swim", Context.MODE_PRIVATE)
    private val dir = File(app.filesDir, "sessions").apply { mkdirs() }
    private val olderFile = File(app.filesDir, "older.txt")

    var plan: SwimPlan
        get() = prefs.getString("plan", null)
            ?.let { runCatching { SwimPlan.fromJson(JSONObject(it)) }.getOrNull() } ?: SwimPlan.DEFAULT
        set(value) {
            if (value.pool != plan.pool) prefs.edit().putLong(POOL_AT, System.currentTimeMillis()).apply()
            prefs.edit().putString("plan", value.toJson().toString()).apply()
        }

    /** The month that is running, null when there is none. */
    var month: Month?
        get() = prefs.getString("month", null)?.let { runCatching { Month.fromJson(JSONObject(it)) }.getOrNull() }
        set(value) = prefs.edit().putString("month", value?.toJson()?.toString()).apply()

    /** Counts the months that were started, so that the next one brings other sessions. */
    var months: Int
        get() = prefs.getInt("months", 0)
        private set(value) = prefs.edit().putInt("months", value).apply()

    /** Metres per week; 0 means no goal. */
    var weekGoal: Int
        get() = prefs.getInt("weekGoal", 0)
        set(value) = prefs.edit().putInt("weekGoal", value).apply()

    var keepScreenOn: Boolean
        get() = prefs.getBoolean("screenOn", true)
        set(value) = prefs.edit().putBoolean("screenOn", value).apply()

    /** Whether the explanation of a session is read out. */
    var voice: Boolean
        get() = prefs.getBoolean("voice", true)
        set(value) = prefs.edit().putBoolean("voice", value).apply()

    /** The days of the week on which the user swims. */
    var days: Set<DayOfWeek>
        get() = prefs.getString("days", "").orEmpty().map { DayOfWeek.of(it.digitToInt()) }.toSet()
        set(value) = prefs.edit().putString("days", value.sorted().joinToString("") { "${it.value}" }).apply()

    /** Whether the phone reminds of the session on those days, and when: in minutes after midnight. */
    var reminder: Boolean
        get() = prefs.getBoolean("reminder", false)
        set(value) = prefs.edit().putBoolean("reminder", value).apply()
    var remindTime: Int
        get() = prefs.getInt("remindTime", 18 * 60)
        set(value) = prefs.edit().putInt("remindTime", value).apply()

    /** Whether the swims go on to Samsung Health, and which ones are there already. */
    var health: Boolean
        get() = prefs.getBoolean("health", false)
        set(value) = prefs.edit().putBoolean("health", value).apply()
    var sent: Set<String>
        get() = prefs.getStringSet("sent", null).orEmpty().toSet()
        set(value) = prefs.edit().putStringSet("sent", value).apply()

    /** The swims from before this app, out of Samsung Health. What this app has itself stays out, also after it is deleted here. */
    var older: List<SwimResult>
        get() = if (olderFile.exists()) olderFile.readLines().mapNotNull(::olderSwim) else emptyList()
        set(value) {
            olderFile.replace(value.without(results()).joinToString("\n") { "${it.startedAt} ${it.distance} ${it.durationMs}" })
        }

    /** What else the user swam before. Only the sum is known. */
    var byHand: Total
        get() = Total(prefs.getInt("handMetres", 0), prefs.getInt("handSwims", 0), prefs.getInt("handMinutes", 0))
        set(value) = prefs.edit().putInt("handMetres", value.metres).putInt("handSwims", value.swims).putInt("handMinutes", value.minutes).apply()

    init {
        // Up to 2.3 there were ready workouts of half an hour. They go here too, unless they were changed.
        if (!prefs.getBoolean(NO_HALF_HOUR, false)) {
            val left = plan.workouts.filterNot { it.name in HALF_HOUR && it.metres == 900 }
            if (left.size < plan.workouts.size) plan = plan.copy(workouts = left.ifEmpty { SwimPlan.DEFAULT.workouts })
            prefs.edit().putBoolean(NO_HALF_HOUR, true).apply()
        }
        // Up to 2.4 a month had 30 sessions, six a week.
        if (!prefs.getBoolean(FOUR_A_WEEK, false)) {
            prefs.edit().putBoolean(FOUR_A_WEEK, true).apply()
            month?.let {
                month = it.shortened(results())
                sendPlan {}
            }
        }
    }

    fun startMonth(level: MonthPlan.Level) {
        month = Month(level, months, now())
        months++
    }

    fun results(): List<SwimResult> = dir.listFiles { f -> f.extension == "json" }.orEmpty()
        .mapNotNull { swim(it.readText()) }
        .sortedByDescending { it.startedAt }

    fun delete(result: SwimResult) {
        file(result.id).delete()
    }

    /** Start, metres and time. The first 2.8 had them as JSON, and hundreds of those are slow to read. */
    private fun olderSwim(line: String): SwimResult? {
        val (start, metres, time) = line.split(' ').mapNotNull(String::toLongOrNull).takeIf { it.size == 3 } ?: return swim(line)
        return olderSwim(start, metres.toInt(), time)
    }

    private fun swim(json: String) = runCatching { SwimResult.fromJson(JSONObject(json)) }.getOrNull()

    private fun file(id: String) = File(dir, "$id.json")

    /** Whether this session is still kept, even when it cannot be read. */
    fun has(id: String) = file(id).exists()

    /** What the watch gets: the next sessions of the month, then the user's own workouts. */
    fun watchPlan(): SwimPlan = plan.let { it.copy(workouts = month?.next(results()).orEmpty() + it.workouts) }

    /** Stored by the Data Layer until the watch is reachable. */
    fun sendPlan(onDone: (Boolean) -> Unit) {
        val request = PutDataMapRequest.create(Sync.PLAN_PATH)
        request.dataMap.putString(Sync.KEY_JSON, watchPlan().toJson().toString())
        Wearable.getDataClient(app).putDataItem(request.asPutDataRequest().setUrgent())
            .addOnCompleteListener { onDone(it.isSuccessful) }
    }

    /** Keeps the results from the watch, and then offers it the next sessions of the month. */
    fun receive(items: List<DataItem>) {
        items.mapNotNull(::save).maxByOrNull { it.startedAt }?.let(::renewWatch)
    }

    /** The pool of the last swim stays, because it may have been chosen on the watch. */
    fun renewWatch(last: SwimResult) {
        if (month == null) return
        if (last.pool != plan.pool && last.startedAt > prefs.getLong(POOL_AT, 0)) plan = plan.copy(pool = last.pool)
        sendPlan {}
    }

    /** Saves a result from the watch and then removes it from the shared storage. */
    private fun save(item: DataItem): SwimResult? {
        val json = DataMapItem.fromDataItem(item).dataMap.getString(Sync.KEY_JSON) ?: return null
        val result = swim(json) ?: return null
        if (file(result.id).replace(json)) Wearable.getDataClient(app).deleteDataItems(item.uri)
        return result
    }

    /** Catches results that arrived before this app was installed. */
    fun fetchResults(onDone: () -> Unit) {
        Wearable.getDataClient(app).dataItems.addOnSuccessListener { items ->
            receive(items.filter { it.uri.isResult() }.map { it.freeze() })
            items.release()
            onDone()
        }
    }

    private companion object {
        const val POOL_AT = "poolAt"
        const val NO_HALF_HOUR = "noHalfHour"
        const val FOUR_A_WEEK = "fourAWeek"
        val HALF_HOUR = listOf("1. تقنية 30 د", "2. تحمل 30 د", "3. وتيرة 30 د")
    }
}

/** Writes aside and renames, so that a half-written file never counts. */
private fun File.replace(text: String): Boolean {
    val temp = File(parentFile, "$nameWithoutExtension.tmp")
    temp.writeText(text)
    return temp.renameTo(this)
}

/** A swim that this app has [own] counts only there. */
fun List<SwimResult>.without(own: List<SwimResult>) = filter { swim -> own.none(swim::overlaps) }

/** Sends everything and tells how it went, also when the screen is already closed by then. */
fun Activity.sendToWatch(store: Store) {
    val app = applicationContext
    store.sendPlan { ok ->
        val text = if (ok) "تصيفط. الساعة غادي تاخدو ملي تكون قريبة" else "ما تصيفطش. تأكد من تطبيق Galaxy Wearable"
        Toast.makeText(app, text, Toast.LENGTH_LONG).show()
    }
}

/** Opens a screen of another app, or says that it is not there. */
fun Activity.open(intent: Intent) = try {
    startActivity(intent)
} catch (_: ActivityNotFoundException) {
    Toast.makeText(this, "ما لقيتش التطبيق اللي كيحل هادشي", Toast.LENGTH_LONG).show()
}

/** Only this app's screens stay on; the phone's own timeout is untouched. */
fun Activity.applyScreenOn(store: Store) {
    if (store.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
}

fun Uri.isResult() = path.orEmpty().startsWith(Sync.RESULT_PREFIX)
