package com.dotforge.visualiser

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.dotforge.AppGraph
import com.dotforge.R
import com.dotforge.composition.VisualStyle
import com.dotforge.device.Animation
import com.dotforge.device.Frame
import com.dotforge.engine.DisplayRequest
import com.dotforge.engine.Priority
import com.dotforge.system.FeatureTiming
import com.dotforge.ui.MainActivity
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The Live music visualiser's state, shared by the Glyph tab switch, the Quick Settings tile and the service. */
object LiveVisualiser {
    const val ID = "live"

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _usingMic = MutableStateFlow(false)
    /** True when Android gave no music data and the microphone is used instead. */
    val usingMic: StateFlow<Boolean> = _usingMic.asStateFlow()

    private val _music = MutableStateFlow(false)
    /** True while music plays (the matrix is driven only then). */
    val music: StateFlow<Boolean> = _music.asStateFlow()

    internal fun set(running: Boolean, usingMic: Boolean = false, music: Boolean = false) {
        _running.value = running
        _usingMic.value = usingMic
        _music.value = music
    }

    internal fun setMic(on: Boolean) { _usingMic.value = on }
    internal fun setMusic(on: Boolean) { _music.value = on }

    /** Starts the service; false when Android refuses (e.g. started from the background). */
    fun start(context: Context): Boolean = runCatching {
        context.startForegroundService(Intent(context, LiveVisualiserService::class.java))
        true
    }.getOrDefault(false)

    fun stop(context: Context) {
        context.stopService(Intent(context, LiveVisualiserService::class.java))
        set(false)
    }
}

/**
 * Drives the matrix (app channel, through the arbiter) from what is playing, at about 30 fps, but only while
 * music plays. A foreground service of type microphone, as Visualizer and the microphone fallback both need
 * RECORD_AUDIO while DotForge is in the background.
 */
class LiveVisualiserService : Service() {
    @Volatile private var engine: VisualiserEngine? = null
    private val main = MainScope()
    /** Set first thing in [onDestroy]: a frame still being drawn on the engine's thread must not light the Glyph. */
    @Volatile private var stopped = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val started = runCatching {
            startForeground(NOTIFICATION_ID, notification(false), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        }.isSuccess
        if (!started) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (engine == null) {
            val e = VisualiserEngine(
                this, AppGraph.profile, { AppGraph.toys.visualStyle },
                { AppGraph.features.sensitivity.value.rangeDb to AppGraph.features.timing(FeatureTiming.MUSIC).value.speed },
            ) { frame -> onFrame(frame) }
            if (!e.start()) {
                e.close()
                stopSelf()
                return START_NOT_STICKY
            }
            engine = e
            LiveVisualiser.set(true, e.usingMic.value)
            main.launch {
                e.usingMic.collect { mic ->
                    LiveVisualiser.setMic(mic)
                    getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, notification(mic))
                }
            }
            LiveTileService.refresh(this)
        }
        return START_STICKY
    }

    /** "One of my designs": its still, made once per design. */
    private var mine: Pair<String?, Frame?>? = null

    private fun design(): Frame? {
        val id = AppGraph.features.musicDesign.value
        if (mine?.first != id || mine == null) mine = id to AppGraph.designAnimation(id)?.let(com.dotforge.device.Posters::of)
        return mine?.second
    }

    private fun onFrame(pixels: IntArray) {
        if (stopped) return
        val e = engine ?: return
        val playing = e.musicActive()
        LiveVisualiser.setMusic(playing)
        listenForShake(AppGraph.features.shakeSkip.value)
        // "While music plays" keeps the Glyph dark between songs; "Until I turn it off" shows the quiet outline
        if (playing || !AppGraph.features.mediaOnly.value) {
            val brightness = AppGraph.features.timing(FeatureTiming.MUSIC).value.brightness
            val own = if (AppGraph.features.musicMine.value) design() else null
            val drawn = Frame.of(AppGraph.profile, pixels)
            val shown = own?.let { VisualiserDesign.frame(it, VisualiserDesign.loudness(drawn)) } ?: drawn
            val frame = shown.let { if (brightness < 100) it.scaled(brightness / 100f) else it }
            AppGraph.arbiter.post(DisplayRequest(LiveVisualiser.ID, Priority.LIVE, Animation.single(frame, 1_000), loop = true, label = "Music"))
            // stopped while this frame was drawn: take it straight back off
            if (stopped) AppGraph.arbiter.remove(LiveVisualiser.ID)
        } else if (AppGraph.arbiter.has(LiveVisualiser.ID)) {
            AppGraph.arbiter.remove(LiveVisualiser.ID)
        }
    }

    // ---- Shake to skip: a firm shake while the visualiser runs plays the next song
    private var shaking = false
    private var lastAccel: FloatArray? = null
    private var lastSkip = 0L
    private val shake = object : android.hardware.SensorEventListener {
        override fun onSensorChanged(ev: android.hardware.SensorEvent) {
            val now = ev.values.copyOf()
            val shook = com.dotforge.system.BatteryEvents.isShake(lastAccel, now, SKIP_SHAKE)
            lastAccel = now
            val t = System.currentTimeMillis()
            if (!shook || t - lastSkip < 2_000) return
            lastSkip = t
            val audio = getSystemService(android.media.AudioManager::class.java) ?: return
            if (!audio.isMusicActive) return
            audio.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_NEXT))
            audio.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_MEDIA_NEXT))
        }

        override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) = Unit
    }

    @Synchronized private fun listenForShake(want: Boolean) {
        val on = want && !stopped
        if (on == shaking) return
        shaking = on
        lastAccel = null
        val sensors = getSystemService(android.hardware.SensorManager::class.java) ?: return
        if (on) sensors.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)?.let { sensors.registerListener(shake, it, android.hardware.SensorManager.SENSOR_DELAY_GAME) }
        else sensors.unregisterListener(shake)
    }

    override fun onDestroy() {
        stopped = true
        listenForShake(false)
        engine?.close()
        engine = null
        main.cancel()
        AppGraph.arbiter.remove(LiveVisualiser.ID)
        LiveVisualiser.set(false)
        LiveTileService.refresh(this)
        super.onDestroy()
    }

    private fun notification(mic: Boolean): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.createNotificationChannel(NotificationChannel(CHANNEL, "Music visualiser", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(
            this, 1, Intent(this, LiveVisualiserService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_toy)
            .setContentTitle("Music on the Glyph Matrix")
            .setContentText(if (mic) "Using the microphone: Android gave no music data." else "Lights follow what's playing.")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Stop", stop).build())
            .setOngoing(true)
            // as quiet as Android allows for a foreground service: no sound, buzz or time, kept off the lock screen
            // and off watches. (A minimum-importance channel would make Android add its own "running in the
            // background" notice, so the channel stays at low.)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setLocalOnly(true)
            .setVisibility(Notification.VISIBILITY_SECRET)
            .setCategory(Notification.CATEGORY_SERVICE)
            .build()
    }

    companion object {
        /** Firmer than the torch's shake, so dancing with the phone doesn't skip. */
        private const val SKIP_SHAKE = 18f
        private const val CHANNEL = "live"
        private const val NOTIFICATION_ID = 7
        private const val ACTION_STOP = "com.dotforge.live.STOP"
    }
}

/** Quick Settings tile for the Live visualiser. Opens DotForge when the microphone permission is still needed. */
class LiveTileService : TileService() {
    override fun onStartListening() = update(LiveVisualiser.running.value)

    override fun onClick() {
        if (LiveVisualiser.running.value) {
            LiveVisualiser.stop(this)
            update(false)
            return
        }
        val engineOk = checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (engineOk && LiveVisualiser.start(this)) {
            update(true)
        } else {
            // the switch on the Glyph tab asks for the permission (or starts it from the foreground)
            val intent = Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_LIVE, true)
                .putExtra(MainActivity.EXTRA_LIVE_TOKEN, MainActivity.liveToken).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivityAndCollapse(PendingIntent.getActivity(this, 2, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }
    }

    private fun update(on: Boolean) {
        qsTile?.apply {
            state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            updateTile()
        }
    }

    companion object {
        fun refresh(context: Context) {
            runCatching { requestListeningState(context, android.content.ComponentName(context, LiveTileService::class.java)) }
        }
    }
}

/** "One of my designs" with the music: the design's still, dim when quiet and full on the beat. Pure; tested. */
object VisualiserDesign {
    /** The quietest the design gets. */
    const val FLOOR = 0.2f

    /** How loud a drawn visualiser frame is, 0 to 1: its brightest third of dots, averaged. */
    fun loudness(drawn: Frame): Float {
        val lit = drawn.profile.ledCells.map { drawn.pixels[it] }.sortedDescending()
        val top = lit.take((lit.size / 3).coerceAtLeast(1))
        return (top.average() / 255.0).toFloat().coerceIn(0f, 1f)
    }

    fun frame(design: Frame, loud: Float): Frame = design.scaled(FLOOR + (1f - FLOOR) * loud.coerceIn(0f, 1f))
}

/** The style both the Live visualiser and the DF Music toy draw. */
fun VisualStyle.next(): VisualStyle = VisualStyle.entries[(ordinal + 1) % VisualStyle.entries.size]
