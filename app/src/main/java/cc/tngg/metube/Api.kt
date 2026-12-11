package cc.tngg.metube

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.util.concurrent.TimeUnit

/**
 * Thin client for MeTube's HTTP API (alexta69/metube).
 *
 * Endpoints used:
 *   GET  /history   -> {"done":[...], "queue":[...], "pending":[...]}
 *   POST /add       -> {"url","download_type","quality","format",...}
 *   POST /delete    -> {"ids":[...],"where":"queue"|"done","delete_files":bool}
 *   GET  /version   -> {"version":"...","yt-dlp":"..."}
 *   GET  /download/<filename> serves finished files.
 */
object Api {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /** File transfers can run to hundreds of megabytes, so no read timeout. */
    private val streamClient = client.newBuilder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private val JSON = "application/json; charset=utf-8".toMediaType()

    fun baseUrl(s: Settings): String {
        var b = s.baseUrl.trim()
        if (b.isEmpty()) return ""
        if (!b.startsWith("http://") && !b.startsWith("https://")) b = "https://$b"
        return b.trimEnd('/')
    }

    private fun builder(s: Settings, path: String): Request.Builder {
        val base = baseUrl(s)
        check(base.isNotEmpty()) { "No MeTube server configured" }
        val b = Request.Builder().url(base + path)
        if (s.username.isNotBlank()) {
            b.header("Authorization", Credentials.basic(s.username, s.password))
        }
        return b
    }

    suspend fun get(s: Settings, path: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            client.newCall(builder(s, path).get().build()).execute().use { r ->
                val body = r.body?.string().orEmpty()
                if (!r.isSuccessful) error("HTTP ${r.code} ${body.take(160)}".trim())
                body
            }
        }
    }

    suspend fun postJson(s: Settings, path: String, json: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = builder(s, path)
                    .post(json.toRequestBody(JSON))
                    .build()
                client.newCall(req).execute().use { r ->
                    val body = r.body?.string().orEmpty()
                    if (!r.isSuccessful) error("HTTP ${r.code} ${body.take(160)}".trim())
                    body
                }
            }
        }

    suspend fun add(s: Settings, body: String): Result<String> = postJson(s, "/add", body)

    /**
     * Removing an item from the live queue is /delete with where=queue;
     * /cancel-add is a different thing entirely (it aborts URL resolution).
     */
    suspend fun removeQueued(s: Settings, ids: List<String>): Result<String> =
        postJson(s, "/delete", idsJson(ids, "queue", deleteFiles = false))

    suspend fun deleteDone(s: Settings, ids: List<String>, deleteFiles: Boolean = true): Result<String> =
        postJson(s, "/delete", idsJson(ids, "done", deleteFiles))

    private fun idsJson(ids: List<String>, where: String, deleteFiles: Boolean): String {
        val arr = ids.joinToString(",") { "\"" + it.replace("\\", "\\\\").replace("\"", "\\\"") + "\"" }
        return """{"ids":[$arr],"where":"$where","delete_files":$deleteFiles}"""
    }

    fun filePath(filename: String): String {
        val encoded = filename.split("/").joinToString("/") { android.net.Uri.encode(it) }
        return "/download/" + encoded
    }

    fun fileUrl(s: Settings, filename: String): String = baseUrl(s) + filePath(filename)

    /** Caller must close the response. Streaming client, no read timeout. */
    suspend fun openDownload(s: Settings, filename: String): Response = withContext(Dispatchers.IO) {
        streamClient.newCall(builder(s, filePath(filename)).get().build()).execute()
    }
}
