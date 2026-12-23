package com.remote.swim.phone

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.view.WindowManager
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.remote.swim.core.SwimPlan
import com.remote.swim.core.SwimResult
import com.remote.swim.core.Sync
import org.json.JSONObject
import java.io.File

/** The plan and all results on the phone, plus the exchange with the watch. */
class Store(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("swim", Context.MODE_PRIVATE)
    private val dir = File(app.filesDir, "sessions").apply { mkdirs() }

    var plan: SwimPlan
        get() = prefs.getString("plan", null)
            ?.let { runCatching { SwimPlan.fromJson(JSONObject(it)) }.getOrNull() } ?: SwimPlan.DEFAULT
        set(value) = prefs.edit().putString("plan", value.toJson().toString()).apply()

    /** Metres per week; 0 means no goal. */
    var weekGoal: Int
        get() = prefs.getInt("weekGoal", 0)
        set(value) = prefs.edit().putInt("weekGoal", value).apply()

    var keepScreenOn: Boolean
        get() = prefs.getBoolean("screenOn", true)
        set(value) = prefs.edit().putBoolean("screenOn", value).apply()

    fun results(): List<SwimResult> = dir.listFiles { f -> f.extension == "json" }.orEmpty()
        .mapNotNull { runCatching { SwimResult.fromJson(JSONObject(it.readText())) }.getOrNull() }
        .sortedByDescending { it.startedAt }

    fun delete(result: SwimResult) {
        File(dir, "${result.id}.json").delete()
    }

    /** Stored by the Data Layer until the watch is reachable. */
    fun sendPlan(onDone: (Boolean) -> Unit) {
        val request = PutDataMapRequest.create(Sync.PLAN_PATH)
        request.dataMap.putString(Sync.KEY_JSON, plan.toJson().toString())
        Wearable.getDataClient(app).putDataItem(request.asPutDataRequest().setUrgent())
            .addOnCompleteListener { onDone(it.isSuccessful) }
    }

    /** Saves a result from the watch and then removes it from the shared storage. */
    fun receive(item: DataItem) {
        val json = DataMapItem.fromDataItem(item).dataMap.getString(Sync.KEY_JSON) ?: return
        val result = runCatching { SwimResult.fromJson(JSONObject(json)) }.getOrNull() ?: return
        // Write aside and rename, so that a half-written file never counts as a session.
        val temp = File(dir, "${result.id}.tmp")
        temp.writeText(json)
        if (temp.renameTo(File(dir, "${result.id}.json"))) Wearable.getDataClient(app).deleteDataItems(item.uri)
    }

    /** Catches results that arrived before this app was installed. */
    fun fetchResults(onDone: () -> Unit) {
        Wearable.getDataClient(app).dataItems.addOnSuccessListener { items ->
            items.filter { it.uri.isResult() }.forEach { receive(it.freeze()) }
            items.release()
            onDone()
        }
    }
}

/** Only this app's screens stay on; the phone's own timeout is untouched. */
fun Activity.applyScreenOn(store: Store) {
    if (store.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
}

fun Uri.isResult() = path.orEmpty().startsWith(Sync.RESULT_PREFIX)
