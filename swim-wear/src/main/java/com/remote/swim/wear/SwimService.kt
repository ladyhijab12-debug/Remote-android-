package com.remote.swim.wear

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import androidx.concurrent.futures.await
import androidx.health.services.client.ExerciseUpdateCallback
import androidx.health.services.client.HealthServices
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.ExerciseConfig
import androidx.health.services.client.data.ExerciseLapSummary
import androidx.health.services.client.data.ExerciseType
import androidx.health.services.client.data.ExerciseUpdate
import com.remote.swim.core.Cue
import com.remote.swim.core.SwimEngine
import com.remote.swim.core.SwimResult
import com.remote.swim.core.Workout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** Owns the running workout: sensors, clock and vibration keep going when the screen is off. */
class SwimService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val exercise by lazy { HealthServices.getClient(this).exerciseClient }
    private val store by lazy { Store(this) }
    private var wakeLock: PowerManager.WakeLock? = null
    private var startRequested = false
    private var exerciseStarted = false

    private val callback = object : ExerciseUpdateCallback {
        override fun onRegistered() = Unit
        override fun onRegistrationFailed(throwable: Throwable) = sensorsFailed(throwable)
        override fun onLapSummaryReceived(lapSummary: ExerciseLapSummary) = Unit
        override fun onAvailabilityChanged(dataType: DataType<*, *>, availability: Availability) = Unit

        override fun onExerciseUpdateReceived(update: ExerciseUpdate) {
            val e = engine ?: return
            val metrics = update.latestMetrics
            // Strokes first: they belong to the length that is about to be closed.
            metrics.getData(DataType.SWIMMING_STROKES).forEach {
                e.onStrokes(it.value.toInt(), it.endDurationFromBoot.toMillis())
            }
            metrics.getData(DataType.SWIMMING_LAP_COUNT).forEach {
                e.onLengths(it.value.toInt(), it.endDurationFromBoot.toMillis())
            }
            metrics.getData(DataType.HEART_RATE_BPM).lastOrNull()?.let { e.onHeartRate(it.value.toInt()) }
            // Another app may have taken over the sensors; the button still works.
            if (exerciseStarted && update.exerciseStateInfo.state.isEnded) {
                exerciseStarted = false
                sensors = Sensors.LOST
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // The activity creates the engine; without one there is nothing to run.
        if (engine == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (wakeLock != null) return START_NOT_STICKY
        goForeground()
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "swim:workout").apply { acquire(4 * 3600_000L) }
        scope.launch { startSensors() }
        scope.launch { run() }
        return START_NOT_STICKY
    }

    private suspend fun run() {
        var saved = 0
        while (true) {
            val e = engine ?: break
            val now = SystemClock.elapsedRealtime()
            e.tick(now)
            // After a late batch several cues can pile up; only the last one is still true.
            e.drainCues().lastOrNull()?.let(::vibrate)
            val result = e.result(now)
            if (result.reps.size != saved) {
                saved = result.reps.size
                store.saveCheckpoint(result)
            }
            if (e.isFinished) {
                store.saveCheckpoint(result)
                store.sendCheckpoint()
                lastResult = result
                engine = null
                break
            }
            delay(200)
        }
        withContext(NonCancellable) { stopSensors() }
        stopSelf()
    }

    private suspend fun startSensors() {
        try {
            val capabilities = withTimeout(SENSOR_TIMEOUT_MS) { exercise.getCapabilitiesAsync().await() }
            if (ExerciseType.SWIMMING_POOL !in capabilities.supportedExerciseTypes) {
                sensors = Sensors.MANUAL
                return
            }
            val wanted = buildSet<DataType<*, *>> {
                if (granted(Manifest.permission.ACTIVITY_RECOGNITION)) {
                    add(DataType.SWIMMING_LAP_COUNT)
                    add(DataType.SWIMMING_STROKES)
                }
                if (granted(Manifest.permission.BODY_SENSORS)) add(DataType.HEART_RATE_BPM)
            }
            val types = wanted intersect
                capabilities.getExerciseTypeCapabilities(ExerciseType.SWIMMING_POOL).supportedDataTypes
            if (types.isEmpty()) {
                sensors = Sensors.MANUAL
                return
            }
            exercise.setUpdateCallback(callback)
            val config = ExerciseConfig.builder(ExerciseType.SWIMMING_POOL)
                .setDataTypes(types)
                .setIsAutoPauseAndResumeEnabled(false)
                .setIsGpsEnabled(false)
                .setSwimmingPoolLengthMeters(poolLength.toFloat())
                .build()
            startRequested = true
            withTimeout(SENSOR_TIMEOUT_MS) { exercise.startExerciseAsync(config).await() }
            exerciseStarted = true
            sensors = if (DataType.SWIMMING_LAP_COUNT in types) Sensors.AUTO else Sensors.MANUAL
        } catch (e: Exception) {
            sensorsFailed(e)
        }
    }

    private suspend fun stopSensors() {
        if (!startRequested) return
        exerciseStarted = false
        // Also after a start that timed out: it may still have reached Health Services.
        runCatching { withTimeout(SENSOR_TIMEOUT_MS) { exercise.endExerciseAsync().await() } }
            .onFailure { Log.w(TAG, "Ending the exercise failed", it) }
        runCatching { withTimeout(SENSOR_TIMEOUT_MS) { exercise.clearUpdateCallbackAsync(callback).await() } }
            .onFailure { Log.w(TAG, "Removing the callback failed", it) }
    }

    private fun sensorsFailed(e: Throwable) {
        Log.w(TAG, "No swim sensors, counting by button only", e)
        sensors = Sensors.MANUAL
    }

    private fun granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun vibrate(cue: Cue) {
        val pattern = when (cue) {
            Cue.SWIM -> longArrayOf(0, 700)
            Cue.REST -> longArrayOf(0, 250, 150, 250)
            Cue.GET_READY -> longArrayOf(0, 120)
            Cue.FINISHED -> longArrayOf(0, 400, 200, 400, 200, 800)
        }
        getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createWaveform(pattern, -1))
    }

    private fun goForeground() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "حصة السباحة", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, SwimActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("الحصة خدامة")
            .setContentIntent(open)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_WORKOUT)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH)
        } else {
            startForeground(1, notification)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        wakeLock?.let { if (it.isHeld) it.release() }
        running = false
        super.onDestroy()
    }

    enum class Sensors { STARTING, AUTO, MANUAL, LOST }

    companion object {
        private const val TAG = "SwimService"
        private const val SENSOR_TIMEOUT_MS = 10_000L
        private const val CHANNEL = "workout"

        /** The running workout, null when there is none. Only touched on the main thread. */
        var engine: SwimEngine? = null
            private set
        var lastResult: SwimResult? = null
            private set
        var sensors = Sensors.STARTING
            private set
        private var poolLength = 25
        private var running = false

        fun clearResult() {
            lastResult = null
        }

        fun start(context: Context, workout: Workout, pool: Int, cssSec: Int) {
            // The previous service may still be releasing the sensors.
            if (running) return
            running = true
            lastResult = null
            sensors = Sensors.STARTING
            poolLength = pool
            engine = SwimEngine(workout, pool, cssSec, System.currentTimeMillis(), SystemClock.elapsedRealtime())
            context.startForegroundService(Intent(context, SwimService::class.java))
        }
    }
}
