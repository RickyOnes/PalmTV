package com.rickyone.palmtv.player















object PlaylistWindow {

    
    private val byPid = java.util.concurrent.ConcurrentHashMap<String, LongArray>()

    fun remember(pid: String, segMs: Long, count: Int) {
        if (pid.isEmpty() || segMs <= 0 || count <= 0) return
        byPid[pid] = longArrayOf(segMs, count.toLong())
    }

    
    fun windowMs(pid: String): Long {
        val v = byPid[pid] ?: return 0L
        return v[0] * v[1]
    }

    
    fun segMs(pid: String): Long = byPid[pid]?.get(0) ?: 0L

    




    fun rememberFromManifest(pid: String, manifest: String): Boolean {
        if (pid.isEmpty() || !manifest.contains("#EXTM3U")) return false
        val durs = Regex("#EXTINF:\\s*([0-9]+(?:\\.[0-9]+)?)").findAll(manifest)
            .mapNotNull { it.groupValues[1].toDoubleOrNull() }.toList()
        val maxDur = durs.maxOrNull() ?: return false
        remember(pid, (maxDur * 1000).toLong(), durs.size)
        return true
    }
}
