package com.loqy.music.playback

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.RemoteViews
import com.loqy.music.MainActivity
import com.loqy.music.R
import com.loqy.music.ui.ArtCache
import java.util.concurrent.Executors

/** Widget de pantalla de inicio: carátula, título y controles. Funciona mientras el reproductor está activo. */
class PlayerWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        push(context, appWidgetManager, appWidgetIds, null)
        loadArtAndPush(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val player = PlayerHub.player
        when (intent.action) {
            ACTION_PLAY_PAUSE -> if (player != null) {
                if (player.isPlaying) VolumeControl.pauseWithFade() else VolumeControl.playWithFade()
            } else openApp(context)
            ACTION_NEXT -> if (player != null) player.seekToNextMediaItem() else openApp(context)
            ACTION_PREVIOUS -> if (player != null) player.seekToPreviousMediaItem() else openApp(context)
        }
    }

    companion object {
        private const val ACTION_PLAY_PAUSE = "com.loqy.music.widget.PLAY_PAUSE"
        private const val ACTION_NEXT = "com.loqy.music.widget.NEXT"
        private const val ACTION_PREVIOUS = "com.loqy.music.widget.PREVIOUS"
        private val io = Executors.newSingleThreadExecutor()

        private fun openApp(context: Context) {
            try {
                context.startActivity(
                    Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Exception) { }
        }

        /** Se llama desde el servicio cuando cambia la canción o el estado de reproducción. */
        fun refresh(context: Context) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app)
            val ids = manager.getAppWidgetIds(ComponentName(app, PlayerWidget::class.java))
            if (ids.isEmpty()) return
            push(app, manager, ids, null)
            loadArtAndPush(app)
        }

        private fun loadArtAndPush(context: Context) {
            val player = PlayerHub.player ?: return
            val mediaId = player.currentMediaItem?.mediaId ?: return
            io.execute {
                val art = try { ArtCache.load(context.applicationContext, mediaId, 160) } catch (_: Exception) { null }
                if (art != null) {
                    val manager = AppWidgetManager.getInstance(context)
                    val ids = manager.getAppWidgetIds(ComponentName(context, PlayerWidget::class.java))
                    if (ids.isNotEmpty()) push(context, manager, ids, art)
                }
            }
        }

        private fun push(context: Context, manager: AppWidgetManager, ids: IntArray, art: Bitmap?) {
            val player = PlayerHub.player
            val item = player?.currentMediaItem
            val views = RemoteViews(context.packageName, R.layout.widget_player)
            views.setTextViewText(
                R.id.widget_title,
                item?.mediaMetadata?.title?.toString()?.ifBlank { null } ?: "LOQY Music"
            )
            views.setTextViewText(
                R.id.widget_artist,
                if (item == null) "Toca para abrir"
                else item.mediaMetadata.artist?.toString()?.ifBlank { null } ?: "Artista desconocido"
            )
            views.setImageViewResource(
                R.id.widget_play,
                if (player?.isPlaying == true) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )
            if (art != null) views.setImageViewBitmap(R.id.widget_art, art)
            else if (item == null) views.setImageViewResource(R.id.widget_art, R.drawable.loqy_logo)

            views.setOnClickPendingIntent(R.id.widget_root, openAppIntent(context))
            views.setOnClickPendingIntent(R.id.widget_prev, actionIntent(context, ACTION_PREVIOUS, 1))
            views.setOnClickPendingIntent(R.id.widget_play, actionIntent(context, ACTION_PLAY_PAUSE, 2))
            views.setOnClickPendingIntent(R.id.widget_next, actionIntent(context, ACTION_NEXT, 3))
            manager.updateAppWidget(ids, views)
        }

        private fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        private fun actionIntent(context: Context, action: String, code: Int): PendingIntent =
            PendingIntent.getBroadcast(
                context, code,
                Intent(context, PlayerWidget::class.java).setAction(action),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
    }
}
