package com.rickyone.palmtv.player

import android.content.Context
import android.content.Intent
import com.rickyone.palmtv.data.Log














object PlayerHolder {

    @Volatile
    private var instance: PalmPlayer? = null

    
    fun get(context: Context): PalmPlayer {
        instance?.let { return it }
        synchronized(this) {
            instance?.let { return it }
            val p = PalmPlayer(context.applicationContext)
            instance = p
            Log.i("[player] 创建全局唯一 ExoPlayer（界面与播控服务共用）")
            return p
        }
    }

    










    fun release() {
        synchronized(this) {
            instance?.release()
            instance = null
        }
    }

    




    fun ensureService(context: Context) {
        try {
            context.startService(Intent(context, PlaybackService::class.java))
            Log.i("[session] 播控服务已启动/已在运行（通知栏·锁屏·耳机媒体卡片）")
        } catch (e: Exception) {
            Log.w("[session] 启动媒体播控服务失败: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    


    fun stopService(context: Context) {
        try {
            context.stopService(Intent(context, PlaybackService::class.java))
            Log.i("[session] 播控服务已停止（卡片随之下线）")
        } catch (e: Exception) {
            Log.w("[session] 停止媒体播控服务失败: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    










    @Volatile
    var onSwitchChannel: ((Int) -> Unit)? = null

    
    fun switchChannel(offset: Int) {
        val hook = onSwitchChannel
        if (hook == null) {
            Log.w("[session] 播控切台 ${offset}：界面未注册钩子（忽略）")
            return
        }
        hook.invoke(offset)
    }
}
