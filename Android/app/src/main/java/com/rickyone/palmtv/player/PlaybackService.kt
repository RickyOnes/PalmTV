package com.rickyone.palmtv.player

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.rickyone.palmtv.MainActivity
import com.rickyone.palmtv.data.Log


class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        
        
        val raw = PlayerHolder.get(this).player
        val bridged = object : androidx.media3.common.ForwardingPlayer(raw) {
            override fun seekToNextMediaItem() { PlayerHolder.switchChannel(1) }
            override fun seekToPreviousMediaItem() { PlayerHolder.switchChannel(-1) }
            override fun seekToNext() { PlayerHolder.switchChannel(1) }
            override fun seekToPrevious() { PlayerHolder.switchChannel(-1) }
        }
        val s = MediaSession.Builder(this, bridged)
            
            .setSessionActivity(
                PendingIntent.getActivity(
                    this, 0,
                    Intent(this, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
            .build()
        session = s
        
        addSession(s)
        Log.i("[session] 建立 MediaSession 并注册给服务（卡片标题=频道名、封面=台标，上一台/下一台=切台）")
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session


    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        if (startInForegroundRequired != lastFgLogged) {
            lastFgLogged = startInForegroundRequired
            Log.i("[session] 播控通知：进前台服务=$startInForegroundRequired")
        }
        super.onUpdateNotification(session, startInForegroundRequired)
    }

    
    private var lastFgLogged = false

    
    override fun onTaskRemoved(rootIntent: Intent?) {
        Log.i("[session] 任务被移除 ⇒ 暂停并停止播控服务")
        session?.player?.pause()
        stopSelf()
    }

    override fun onDestroy() {
        session?.let {
            removeSession(it)   
            it.release()        
        }
        session = null
        Log.i("[session] 播控服务销毁（卡片下线）")
        super.onDestroy()
    }
}
