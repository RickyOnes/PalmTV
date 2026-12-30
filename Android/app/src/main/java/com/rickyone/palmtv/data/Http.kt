package com.rickyone.palmtv.data

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit


class AuthExpiredException(message: String) : IOException(message)









object Http {

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    
    fun newRequest(url: String, headers: Map<String, String>): Request =
        Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.build()

    fun getText(url: String, headers: Map<String, String>, timeoutMs: Long): String =
        exec(newRequest(url, headers), timeoutMs)

    fun postForm(url: String, headers: Map<String, String>, form: String, timeoutMs: Long): String {
        val req = Request.Builder()
            .url(url)
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .post(form.toRequestBody(null))
            .build()
        return exec(req, timeoutMs)
    }

    fun postJson(url: String, headers: Map<String, String>, json: String, timeoutMs: Long): String {
        val req = Request.Builder()
            .url(url)
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .post(json.toRequestBody(null))
            .build()
        return exec(req, timeoutMs)
    }

    
    fun getBytes(url: String, headers: Map<String, String>, timeoutMs: Long): ByteArray {
        client.newBuilder().readTimeout(timeoutMs, TimeUnit.MILLISECONDS).build()
            .newCall(newRequest(url, headers)).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403) {
                    throw AuthExpiredException("鉴权失效（HTTP ${resp.code}，token 已过期或被拒）")
                }
                val body = resp.body ?: throw IOException("网络无响应（HTTP ${resp.code}，响应为空）")
                val bytes = body.bytes()
                if (bytes.isEmpty()) throw IOException("网络无响应（HTTP ${resp.code}，响应为空）")
                return bytes
            }
    }


    fun probeGet(url: String, headers: Map<String, String>, timeoutMs: Long): Pair<Int, Int> {
        val c = client.newBuilder()
            .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .build()
        c.newCall(newRequest(url, headers)).execute().use { resp ->
            val len = try {
                resp.peekBody(64L * 1024L).bytes().size
            } catch (e: Exception) {
                0
            }
            return resp.code to len
        }
    }

    private fun exec(req: Request, timeoutMs: Long): String {
        val c = if (timeoutMs > 0) {
            client.newBuilder().readTimeout(timeoutMs, TimeUnit.MILLISECONDS).build()
        } else client
        c.newCall(req).execute().use { resp: Response ->
            
            if (resp.code == 401 || resp.code == 403) {
                throw AuthExpiredException("鉴权失效（HTTP ${resp.code}，token 已过期或被拒）")
            }
            val text = resp.body?.string().orEmpty()
            if (text.isBlank()) {
                throw IOException("网络无响应（HTTP ${resp.code}，响应为空）")
            }
            return text
        }
    }
}
