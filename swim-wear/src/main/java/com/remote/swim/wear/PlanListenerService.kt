package com.remote.swim.wear

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.WearableListenerService
import com.remote.swim.core.Sync

/** Receives the plan from the phone, also while the app is closed. */
class PlanListenerService : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        events.filter { it.type == DataEvent.TYPE_CHANGED && it.dataItem.uri.path == Sync.PLAN_PATH }
            .forEach { event ->
                DataMapItem.fromDataItem(event.dataItem).dataMap.getString(Sync.KEY_JSON)
                    ?.let { Store(this).savePhonePlan(it) }
            }
    }
}
