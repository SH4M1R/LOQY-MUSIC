package com.loqy.music.playback

import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import android.net.Uri
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.loqy.music.data.YouTube
import java.io.IOException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/** The player lives in a service so audio continues with the screen locked. */
class MusicService : MediaSessionService() {
    private var session: MediaSession? = null

    private var retriedKey: String? = null

    @UnstableApi
    override fun onCreate() {
        super.onCreate()
        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent("LOQYMusic/1.0 (Android)")
            .setAllowCrossProtocolRedirects(true)
        val resolver = object : ResolvingDataSource.Resolver {
            override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
                if (dataSpec.uri.scheme != "youtube") return dataSpec
                val id = dataSpec.uri.schemeSpecificPart.orEmpty()
                val direct = YouTube.resolve(id) ?: throw IOException("No se pudo obtener el audio de YouTube")
                return dataSpec.withUri(Uri.parse(direct)).withAdditionalHeaders(
                    mapOf("User-Agent" to "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0")
                )
            }
        }
        val sources = ResolvingDataSource.Factory(DefaultDataSource.Factory(this, http), resolver)
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(sources))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        val prefs = getSharedPreferences("loqy_music_local", MODE_PRIVATE)
        player.setSkipSilenceEnabled(prefs.getBoolean("skip_silence", false))
        VolumeControl.normalizeEnabled = prefs.getBoolean("normalize", false)
        VolumeControl.fadeEnabled = prefs.getBoolean("fade", false)
        PlayerHub.player = player
        SleepTimer.attach(player)
        VolumeControl.attach(player)
        AbLoop.attach(player)
        AudioFx.attach(applicationContext, player)
        VolumeControl.setCrossfade(prefs.getInt("crossfade", 0))
        DjLoqy.configureVoice(
            prefs.getString("dj_voice_name", "").orEmpty(), prefs.getInt("dj_rate", 100), prefs.getInt("dj_pitch", 100)
        )
        DjLoqy.voiceOn = prefs.getBoolean("dj_voice", true)
        DjLoqy.talkLevel = prefs.getInt("dj_talk", 1)
        DjLoqy.attach(applicationContext, player)
        // Si falla un enlace online (caducado, sin red): reintenta una vez y si no, pasa a la siguiente.
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val key = player.currentMediaItem?.mediaId.orEmpty()
                if (!com.loqy.music.data.Online.isOnline(key)) return
                if (YouTube.isYouTube(key)) YouTube.invalidate(YouTube.idOf(key))
                if (retriedKey != key) {
                    retriedKey = key
                    player.prepare()
                    player.play()
                } else if (player.hasNextMediaItem()) {
                    player.seekToNextMediaItem()
                    player.prepare()
                    player.play()
                }
            }
        })
        // Mantiene el widget de inicio al día.
        player.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(
                        Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_IS_PLAYING_CHANGED,
                        Player.EVENT_MEDIA_METADATA_CHANGED
                    )
                ) {
                    PlayerWidget.refresh(applicationContext)
                    runCatching {
                        val item = player.currentMediaItem
                        val json = org.json.JSONObject().apply {
                            put("app", "music")
                            put("playing", player.isPlaying)
                            put("title", item?.mediaMetadata?.title?.toString().orEmpty())
                            put("artist", item?.mediaMetadata?.artist?.toString().orEmpty())
                            put("queue", player.mediaItemCount)
                            put("updated", System.currentTimeMillis())
                        }
                        applicationContext.getSharedPreferences("loqy_share", android.content.Context.MODE_PRIVATE)
                            .edit().putString("summary", json.toString()).apply()
                    }
                }
            }
        })
        session = MediaSession.Builder(this, player).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        SleepTimer.detach()
        VolumeControl.detach()
        AbLoop.detach()
        AudioFx.release()
        DjLoqy.release()
        PlayerHub.player = null
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }
}
