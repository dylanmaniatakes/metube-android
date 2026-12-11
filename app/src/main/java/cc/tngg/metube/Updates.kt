package cc.tngg.metube

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class Release(
    val tag: String,
    val name: String,
    val pageUrl: String,
    val apkUrl: String?,
    val notes: String,
)

/**
 * Update check against the public GitHub releases.
 *
 * The repo may not exist yet, so a 404 is treated as "nothing to report" rather
 * than an error — a check that fails must never look like a broken app.
 */
object Updates {
    const val REPO = "dylanmaniatakes/metube-android"
    private const val API = "https://api.github.com/repos/$REPO/releases/latest"

    /** Newest release found by the last check, for the in-app banner. */
    val available = MutableStateFlow<Release?>(null)

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    /** Returns the release only when it is newer than [currentVersion]. */
    suspend fun check(currentVersion: String): Result<Release?> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "MeTube-Android/$currentVersion")
                .build()
            client.newCall(request).execute().use { response ->
                when {
                    response.code == 404 -> null
                    !response.isSuccessful -> error("GitHub HTTP ${response.code}")
                    else -> parse(response.body?.string().orEmpty())
                        ?.takeIf { isNewer(it.tag, currentVersion) }
                }
            }
        }
    }

    fun parse(json: String): Release? {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return null
        val tag = o.optString("tag_name").takeIf { it.isNotBlank() } ?: return null

        var apk: String? = null
        val assets = o.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val url = asset.optString("browser_download_url")
                if (url.isNotBlank() && asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                    apk = url
                    break
                }
            }
        }

        return Release(
            tag = tag,
            name = o.optString("name").ifBlank { tag },
            pageUrl = o.optString("html_url"),
            apkUrl = apk,
            notes = o.optString("body").trim(),
        )
    }

    fun isNewer(remote: String, current: String): Boolean = compare(remote, current) > 0

    /** "v1.2.0" vs "1.10.0" vs "1.2.0-beta" → integer segment comparison. */
    fun compare(a: String, b: String): Int {
        val left = segments(a)
        val right = segments(b)
        for (i in 0 until maxOf(left.size, right.size)) {
            val l = left.getOrElse(i) { 0 }
            val r = right.getOrElse(i) { 0 }
            if (l != r) return l.compareTo(r)
        }
        return 0
    }

    private fun segments(version: String): List<Int> =
        version.trim()
            .removePrefix("v")
            .removePrefix("V")
            .split('.', '-', '+', '_')
            .map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
}
