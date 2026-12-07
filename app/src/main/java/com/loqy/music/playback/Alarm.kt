package com.loqy.music.playback

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.loqy.music.MainActivity
import com.loqy.music.data.AlarmConfig
import com.loqy.music.data.MusicRepository
import com.loqy.music.data.Track
import java.util.Calendar

/** Despertador con música: programa una alarma del sistema que arranca tu música poco a poco. */
object AlarmScheduler {
    private const val ACTION = "com.loqy.music.ALARM"

    /** Devuelve false si el sistema no permitió programar la alarma. */
    fun schedule(context: Context, config: AlarmConfig): Boolean {
        return try {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, AlarmReceiver::class.java).setAction(ACTION)
            val pending = PendingIntent.getBroadcast(
                context, 4711, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            am.cancel(pending)
            if (!config.enabled) return true
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, config.hour)
                set(Calendar.MINUTE, config.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (cal.timeInMillis <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_YEAR, 1)
            if (config.weekdaysOnly) {
                while (cal.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY ||
                    cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY
                ) cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            val show = PendingIntent.getActivity(
                context, 4712, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
            )
            am.setAlarmClock(AlarmManager.AlarmClockInfo(cal.timeInMillis, show), pending)
            true
        } catch (_: Exception) {
            false
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val repository = MusicRepository(app)
        val config = repository.alarm()
        AlarmScheduler.schedule(app, config) // deja programado el siguiente día
        if (!config.enabled) return
        val pending = goAsync()
        Thread {
            try {
                val all = repository.loadTracks(true).filter { it.durationMs == 0L || it.durationMs >= 60_000L }
                val picked: List<Track> = when {
                    config.source == "fav" -> {
                        val favs = repository.favorites()
                        all.filter { it.key in favs }.shuffled()
                    }
                    config.source.startsWith("pl:") -> {
                        val id = config.source.removePrefix("pl:")
                        val byKey = all.associateBy { it.key }
                        repository.playlists().firstOrNull { it.id == id }?.uris?.mapNotNull(byKey::get).orEmpty()
                    }
                    else -> all.shuffled()
                }.ifEmpty { all.shuffled() }
                if (picked.isEmpty()) {
                    pending.finish()
                    return@Thread
                }
                Handler(Looper.getMainLooper()).post { startPlayback(app, picked.take(60), pending) }
            } catch (_: Exception) {
                pending.finish()
            }
        }.start()
    }

    private fun startPlayback(app: Context, tracks: List<Track>, pending: BroadcastReceiver.PendingResult) {
        try {
            val token = SessionToken(app, ComponentName(app, MusicService::class.java))
            val future = MediaController.Builder(app, token).buildAsync()
            future.addListener({
                try {
                    val controller = future.get()
                    controller.setMediaItems(tracks.map { it.asMediaItem() }, 0, 0L)
                    controller.prepare()
                    VolumeControl.fadeInSlowly(45_000L)
                    controller.play()
                } catch (_: Exception) { /* Sin servicio no hay música; la alarma no puede hacer más. */ }
                Handler(Looper.getMainLooper()).postDelayed({
                    try { MediaController.releaseFuture(future) } catch (_: Exception) { }
                    pending.finish()
                }, 4000L)
            }, ContextCompat.getMainExecutor(app))
        } catch (_: Exception) {
            pending.finish()
        }
    }
}

/** Vuelve a programar el despertador cuando se reinicia el teléfono. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            AlarmScheduler.schedule(context.applicationContext, MusicRepository(context.applicationContext).alarm())
        }
    }
}
