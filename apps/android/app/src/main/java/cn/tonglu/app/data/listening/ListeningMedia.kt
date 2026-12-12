package cn.tonglu.app.data.listening

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import cn.tonglu.app.notify.IslandAdapter
import cn.tonglu.app.notify.IslandLink
import cn.tonglu.app.notify.IslandScene
import cn.tonglu.app.notify.IslandSettings
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/** Controllers keep ownership of playback. Media3 publishes their active transport controls. */
@OptIn(UnstableApi::class)
internal object ListeningMedia {
    internal data class Playback(
        val title: String,
        val playing: Boolean,
        val position: () -> Long,
        val durationMs: Long,
        val setPlaying: (Boolean) -> Unit,
        val stop: () -> Unit,
        val previous: (() -> Unit)? = null,
        val next: (() -> Unit)? = null,
    )

    private val main = Handler(Looper.getMainLooper())
    private var source: Any? = null
    internal var active: Playback? = null
        private set
    internal var service: ListeningMediaService? = null

    fun update(context: Context, owner: Any, playback: Playback) {
        if (!playback.playing && source !== owner) return
        source = owner
        active = playback
        if (IslandSettings.read(context).allows(IslandScene.Listening)) {
            if (service != null) main.post { service?.refresh() }
            else if (playback.playing) start(context)
        }
    }

    fun stop(context: Context, owner: Any) {
        if (source !== owner) return
        source = null
        active = null
        settingsChanged(context)
    }

    fun settingsChanged(context: Context) {
        if (active != null && IslandSettings.read(context).allows(IslandScene.Listening)) start(context)
        else {
            main.post {
                if (active == null || !IslandSettings.read(context).allows(IslandScene.Listening)) {
                    context.stopService(Intent(context, ListeningMediaService::class.java))
                }
            }
        }
    }

    private fun start(context: Context) {
        try {
            context.startService(Intent(context, ListeningMediaService::class.java))
        } catch (error: IllegalStateException) {
            Log.w("ListeningMedia", "无法在后台创建媒体会话", error)
        }
    }
}

@OptIn(UnstableApi::class)
class ListeningMediaService : MediaSessionService() {
    private var session: MediaSession? = null
    private var transport: ListeningTransport? = null

    override fun onCreate() {
        super.onCreate()
        ListeningMedia.service = this
        refresh()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (ListeningMedia.active == null || !IslandSettings.read(this).allows(IslandScene.Listening)) stopSelf()
        else refresh()
        return START_NOT_STICKY
    }

    internal fun refresh() {
        if (transport != null) {
            transport?.refresh()
            return
        }
        if (ListeningMedia.active == null || !IslandSettings.read(this).allows(IslandScene.Listening)) return
        val player = ListeningTransport()
        val created = MediaSession.Builder(this, player)
            .setSessionActivity(IslandAdapter.open(this, IslandLink("listening")))
            .build()
        transport = player
        session = created
        addSession(created)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    internal fun clear() {
        session?.let {
            removeSession(it)
            it.release()
        }
        session = null
        transport?.release()
        transport = null
    }

    override fun onDestroy() {
        if (ListeningMedia.service === this) ListeningMedia.service = null
        clear()
        super.onDestroy()
    }
}

@OptIn(UnstableApi::class)
private class ListeningTransport : SimpleBasePlayer(Looper.getMainLooper()) {
    fun refresh() = invalidateState()

    override fun getState(): State {
        val playback = ListeningMedia.active ?: return State.Builder().build()
        val commands = Player.Commands.Builder()
            .add(Player.COMMAND_PLAY_PAUSE)
            .add(Player.COMMAND_STOP)
            .add(Player.COMMAND_GET_CURRENT_MEDIA_ITEM)
            .add(Player.COMMAND_GET_TIMELINE)
            .add(Player.COMMAND_GET_METADATA)
        commands.addIf(Player.COMMAND_SEEK_TO_PREVIOUS, playback.previous != null)
            .addIf(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM, playback.previous != null)
            .addIf(Player.COMMAND_SEEK_TO_NEXT, playback.next != null)
            .addIf(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, playback.next != null)
        val item = MediaItem.Builder().setMediaMetadata(MediaMetadata.Builder().setTitle(playback.title).build()).build()
        val data = MediaItemData.Builder(playback.title).setMediaItem(item)
            .setDurationUs(playback.durationMs * 1000L).build()
        return State.Builder()
            .setAvailableCommands(commands.build())
            .setPlaylist(listOf(data))
            .setPlaybackState(Player.STATE_READY)
            .setPlayWhenReady(playback.playing, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setContentPositionMs { playback.position() }
            .build()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        ListeningMedia.active?.setPlaying?.invoke(playWhenReady)
        return Futures.immediateVoidFuture()
    }

    override fun handleStop(): ListenableFuture<*> {
        ListeningMedia.active?.stop?.invoke()
        return Futures.immediateVoidFuture()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        val playback = ListeningMedia.active
        when (seekCommand) {
            Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> playback?.previous?.invoke()
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> playback?.next?.invoke()
        }
        return Futures.immediateVoidFuture()
    }
}
