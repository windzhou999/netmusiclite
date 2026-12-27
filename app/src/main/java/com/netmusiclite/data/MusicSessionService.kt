package com.netmusiclite.data

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

class MusicSessionService : MediaSessionService() {

    private var session: MediaSession? = null

    

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        obtainSession()

    

    private fun obtainSession(): MediaSession? {
        session?.let { return it }
        val player: Player = PlayerEngine.sessionPlayerOrNull(this) ?: return null
        return MediaSession.Builder(this, EnginePlayer(player))
            .setSessionActivity(openAppIntent())
            .build()
            .also { session = it }
    }

     
    private fun openAppIntent(): PendingIntent {
        val intent = Intent(this, com.netmusiclite.MainActivity::class.java)
            .putExtra(PlaybackService.EXTRA_OPEN_PLAYER, true)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    

    override fun onUpdateNotification(session: MediaSession) = Unit

    

    override fun onTaskRemoved(rootIntent: Intent?) {
        CrashLogger.step("media3 session onTaskRemoved keep-alive")
    }

    override fun onDestroy() {
        session?.release()
        session = null
        super.onDestroy()
        // 注意：ExoPlayer 不在这里 release —— 它归 PlayerEngine，服务只借了引用
    }

    

    private class EnginePlayer(delegate: Player) : ForwardingPlayer(delegate) {

        

        override fun play() {
            android.util.Log.i("PlayDiag", "media3 session play request")
            PlayerEngine.playAction(PlaybackCommandSource.MEDIA3)
        }

        override fun pause() = PlayerEngine.pauseAction(PlaybackCommandSource.MEDIA3)

         
        override fun setPlayWhenReady(playWhenReady: Boolean) {
            android.util.Log.i("PlayDiag", "media3 session setPlayWhenReady=$playWhenReady")
            if (playWhenReady) {
                PlayerEngine.playAction(PlaybackCommandSource.MEDIA3)
            } else {
                PlayerEngine.pauseAction(PlaybackCommandSource.MEDIA3)
            }
        }

        override fun seekTo(positionMs: Long) = PlayerEngine.seekTo(positionMs)

        // 上/下一首：新老控制器的命令 ID 不同，四个入口都要接
        override fun seekToNext() = PlayerEngine.next()
        override fun seekToPrevious() = PlayerEngine.prev()
        override fun seekToNextMediaItem() = PlayerEngine.next()
        override fun seekToPreviousMediaItem() = PlayerEngine.prev()

        override fun getRepeatMode(): Int = when (PlayerEngine.playMode) {
            PlayMode.SINGLE -> Player.REPEAT_MODE_ONE
            PlayMode.LOOP, PlayMode.SHUFFLE, PlayMode.HEART -> Player.REPEAT_MODE_ALL
        }

        override fun setRepeatMode(repeatMode: Int) {
            val target = when (repeatMode) {
                Player.REPEAT_MODE_ONE -> PlayMode.SINGLE
                else -> if (PlayerEngine.playMode == PlayMode.SINGLE) PlayMode.LOOP else PlayerEngine.playMode
            }
            PlayerEngine.setMode(target)
        }

        override fun getShuffleModeEnabled(): Boolean = PlayerEngine.playMode == PlayMode.SHUFFLE

        override fun setShuffleModeEnabled(shuffleModeEnabled: Boolean) {
            val target = if (shuffleModeEnabled) PlayMode.SHUFFLE else PlayMode.LOOP
            PlayerEngine.setMode(target)
        }

         
        override fun stop() = PlayerEngine.pauseAction(PlaybackCommandSource.MEDIA3)

        

        override fun getAvailableCommands(): Player.Commands =
            super.getAvailableCommands().buildUpon()
                .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                .add(Player.COMMAND_SEEK_TO_NEXT)
                .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                .add(Player.COMMAND_SET_REPEAT_MODE)
                .add(Player.COMMAND_SET_SHUFFLE_MODE)
                .build()
    }
}
