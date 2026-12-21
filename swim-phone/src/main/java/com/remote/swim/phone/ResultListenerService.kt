package com.remote.swim.phone

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.WearableListenerService

/** Receives finished sessions from the watch, also while the app is closed. */
class ResultListenerService : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        val store = Store(this)
        events.filter { it.type == DataEvent.TYPE_CHANGED && it.dataItem.uri.isResult() }
            .forEach { store.receive(it.dataItem) }
    }
}
