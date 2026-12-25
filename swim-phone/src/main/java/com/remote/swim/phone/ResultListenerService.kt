package com.remote.swim.phone

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/** Receives finished sessions from the watch, also while the app is closed. */
class ResultListenerService : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) =
        receive(events.filter { it.type == DataEvent.TYPE_CHANGED && it.dataItem.uri.isResult() }.map { it.dataItem })

    /** This is a background thread: it stays until the swims have gone on, but not for ever. */
    fun receive(items: List<DataItem>) {
        Store(this).receive(items)
        runBlocking { withTimeoutOrNull(MAX_WAIT_MS) { Health(this@ResultListenerService).sync() } }
    }

    private companion object {
        const val MAX_WAIT_MS = 15_000L
    }
}
