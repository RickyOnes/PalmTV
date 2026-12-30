package com.rickyone.palmtv

import android.app.Application
import com.rickyone.palmtv.data.Log












class PalmTvApp : Application() {

    override fun onCreate() {
        super.onCreate()
        Log.init(this)
        
        Log.i("[app] 自研 cKey 可用=${com.rickyone.palmtv.native.SelfCKey.available}")
    }
}
