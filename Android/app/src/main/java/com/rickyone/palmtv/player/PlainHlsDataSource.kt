package com.rickyone.palmtv.player

import android.net.Uri
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import com.rickyone.palmtv.data.Log
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class PlainHlsDataSourceFactory(
    private val delegate: DefaultHttpDataSource.Factory
) : DataSource.Factory {

    override fun createDataSource(): DataSource = PlainHlsDataSource(delegate.createDataSource())

    
    fun setUserAgent(ua: String?): PlainHlsDataSourceFactory {
        delegate.setUserAgent(ua)
        return this
    }

    fun setDefaultRequestProperties(headers: Map<String, String>): PlainHlsDataSourceFactory {
        delegate.setDefaultRequestProperties(headers)
        return this
    }
}


private class PlainHlsDataSource(private val upstream: DataSource) : DataSource {

    
    private var playlist: ByteArrayInputStream? = null

    
    private var pending: ByteArray? = null
    private var pendingPos = 0

    


    private var selfUri: Uri? = null
    private var headers: Map<String, List<String>> = emptyMap()

    override fun open(dataSpec: DataSpec): Long {
        playlist?.close()
        playlist = null
        pending = null
        pendingPos = 0
        selfUri = dataSpec.uri

        val length = upstream.open(dataSpec)
        headers = runCatching { upstream.responseHeaders }.getOrDefault(emptyMap())
        
        val head = ByteArray(7)
        var got = 0
        while (got < head.size) {
            val n = upstream.read(head, got, head.size - got)
            if (n <= 0) break
            got += n
        }
        val isPlaylist = got == head.size && String(head, Charsets.UTF_8) == "#EXTM3U"
        if (!isPlaylist) {
            
            pending = if (got > 0) head.copyOf(got) else null
            return length
        }

        
        val buf = ByteArrayOutputStream(64 * 1024)
        buf.write(head, 0, got)
        val tmp = ByteArray(16 * 1024)
        while (true) {
            val n = upstream.read(tmp, 0, tmp.size)
            if (n <= 0) break
            buf.write(tmp, 0, n)
        }
        upstream.close()
        val text = String(buf.toByteArray(), Charsets.UTF_8)
        val cleaned = HlsPlaylistCleaner.stripUnsupportedKeys(text)
        if (cleaned != text) {
            Log.i("[hls] 清单已清洗：剔掉 ${HlsPlaylistCleaner.countUnsupportedKeys(text)} 行不支持的 #EXT-X-KEY")
        }
        val bytes = cleaned.toByteArray(Charsets.UTF_8)
        playlist = ByteArrayInputStream(bytes)
        return bytes.size.toLong()
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        playlist?.let { return it.read(buffer, offset, length) }
        pending?.let { p ->
            if (pendingPos < p.size) {
                val n = minOf(length, p.size - pendingPos)
                System.arraycopy(p, pendingPos, buffer, offset, n)
                pendingPos += n
                if (pendingPos >= p.size) pending = null
                return n
            }
            pending = null
        }
        return upstream.read(buffer, offset, length)
    }

    override fun getUri(): Uri? = selfUri

    
    override fun getResponseHeaders(): Map<String, List<String>> = headers

    
    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun close() {
        playlist?.close()
        playlist = null
        pending = null
        pendingPos = 0
        upstream.close()
    }
}


object HlsPlaylistCleaner {

    
    private val SUPPORTED = setOf(
        "NONE", "AES-128", "SAMPLE-AES", "SAMPLE-AES-CENC", "SAMPLE-AES-CTR"
    )

    private val METHOD = Regex("METHOD=([^,\\s]+)", RegexOption.IGNORE_CASE)

    private fun unsupported(line: String): Boolean {
        if (!line.trimStart().startsWith("#EXT-X-KEY", ignoreCase = true)) return false
        val m = METHOD.find(line)?.groupValues?.get(1) ?: return false
        return m.uppercase() !in SUPPORTED
    }

    fun countUnsupportedKeys(playlist: String): Int =
        playlist.lineSequence().count { unsupported(it) }

    



    fun stripUnsupportedKeys(playlist: String): String {
        if (!playlist.contains("#EXT-X-KEY", ignoreCase = true)) return playlist
        val sb = StringBuilder(playlist.length)
        var changed = false
        for (raw in playlist.split("\n")) {
            if (unsupported(raw)) {
                changed = true
                continue        
            }
            sb.append(raw).append('\n')
        }
        if (!changed) return playlist
        
        return sb.toString()
    }
}
