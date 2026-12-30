package com.rickyone.palmtv.native



















internal object NativeLib {

    private const val NAME = "palmtv"

    private const val NOT_TRIED = 0
    private const val OK = 1
    private const val BAD = 2

    @Volatile
    private var state = NOT_TRIED

    
    @Volatile
    var error: String? = null
        private set

    
    @Synchronized
    fun ensureLoaded(): Boolean {
        if (state == OK) return true
        if (state == BAD) return false
        return try {
            System.loadLibrary(NAME)
            state = OK
            true
        } catch (t: Throwable) {          
            state = BAD
            error = "${t.javaClass.simpleName}: ${t.message}"
            false
        }
    }
}
