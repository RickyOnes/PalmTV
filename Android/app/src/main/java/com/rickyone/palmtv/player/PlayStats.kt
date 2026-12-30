package com.rickyone.palmtv.player
















object PlayStats {

    
    @Volatile
    var resolveMs: Long = 0

    
    
    @Volatile
    var decryptBytes: Int = 0
    
    @Volatile
    var decryptMs: Long = 0
}
