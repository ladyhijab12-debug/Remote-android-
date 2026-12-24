package com.remote.swim.wear

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.remote.swim.core.SwimPlan
import com.remote.swim.core.SwimResult
import com.remote.swim.core.Sync
import org.json.JSONObject

/** The plan and an unfinished session on the watch, plus the exchange with the phone. */
class Store(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("swim", Context.MODE_PRIVATE)

    var plan: SwimPlan
        get() = prefs.getString(PLAN, null)?.let { parsePlan(it) } ?: SwimPlan.DEFAULT
        set(value) = prefs.edit().putString(PLAN, value.toJson().toString()).apply()

    /** Ignores touches during a workout and does not let the watch leave its screen. */
    var swimLock: Boolean
        get() = prefs.getBoolean(LOCK, true)
        set(value) = prefs.edit().putBoolean(LOCK, value).apply()

    val hasPhonePlan: Boolean get() = prefs.getBoolean(FROM_PHONE, false)

    fun savePhonePlan(json: String) {
        val plan = parsePlan(json) ?: return
        // The same item is read again at every start; it must not undo a pool change made here.
        if (json == prefs.getString(LAST_PHONE_JSON, null)) return
        this.plan = plan
        prefs.edit().putBoolean(FROM_PHONE, true).putString(LAST_PHONE_JSON, json).apply()
    }

    /** The [listener] is held weakly, so the caller keeps it. */
    fun listen(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.registerOnSharedPreferenceChangeListener(listener)

    fun unlisten(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.unregisterOnSharedPreferenceChangeListener(listener)

    /** Catches a plan that was sent while this app was not installed yet. */
    fun fetchPlan() {
        Wearable.getDataClient(app).getDataItems(Uri.parse("wear://*" + Sync.PLAN_PATH))
            .addOnSuccessListener { items ->
                items.forEach { item ->
                    DataMapItem.fromDataItem(item).dataMap.getString(Sync.KEY_JSON)?.let(::savePhonePlan)
                }
                items.release()
            }
    }

    /** Saved after every repetition so that a crash or an empty battery does not lose the session. */
    fun saveCheckpoint(result: SwimResult) =
        prefs.edit().putString(CHECKPOINT, result.toJson().toString()).apply()

    fun sendCheckpoint() {
        val json = prefs.getString(CHECKPOINT, null) ?: return
        runCatching { SwimResult.fromJson(JSONObject(json)) }.getOrNull()?.let(::send)
        prefs.edit().remove(CHECKPOINT).apply()
    }

    /** The Data Layer keeps the item and delivers it when the phone is reachable again. */
    fun send(result: SwimResult) {
        if (result.distance == 0) return
        val request = PutDataMapRequest.create(Sync.RESULT_PREFIX + result.id)
        request.dataMap.putString(Sync.KEY_JSON, result.toJson().toString())
        Wearable.getDataClient(app).putDataItem(request.asPutDataRequest().setUrgent())
    }

    private fun parsePlan(json: String) = runCatching { SwimPlan.fromJson(JSONObject(json)) }.getOrNull()

    private companion object {
        const val PLAN = "plan"
        const val FROM_PHONE = "fromPhone"
        const val LAST_PHONE_JSON = "lastPhoneJson"
        const val LOCK = "lock"
        const val CHECKPOINT = "checkpoint"
    }
}
