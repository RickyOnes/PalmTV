package com.rickyone.palmtv.data

import android.app.Application
import android.content.pm.ApplicationInfo
import android.util.Log as ALog







object Log {

    private const val TAG = "PalmTV"

    @Volatile
    var verbose: Boolean = false
        private set

    fun init(app: Application) {
        
        
        verbose = (app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }

    fun i(msg: String) {
        if (verbose) ALog.i(TAG, msg)
    }

    fun w(msg: String) {
        ALog.w(TAG, msg)
    }

    fun e(msg: String) {
        ALog.e(TAG, msg)
    }

    fun e(msg: String, t: Throwable) {
        ALog.e(TAG, msg, t)
    }
}
