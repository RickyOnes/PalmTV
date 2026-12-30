package com.rickyone.palmtv.native










object JstvSign {

    
    val available: Boolean get() = NativeLib.ensureLoaded()

    private external fun nSignQuery(streamId: String, unixSec: Long): String

    
    fun signQuery(streamId: String, unixSec: Long): String =
        if (NativeLib.ensureLoaded()) nSignQuery(streamId, unixSec) else ""
}
