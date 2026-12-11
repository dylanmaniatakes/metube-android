package cc.tngg.metube

import org.json.JSONArray
import org.json.JSONObject

data class DlItem(
    val id: String,
    val title: String,
    val url: String,
    val type: String,
    val format: String,
    val quality: String,
    val status: String,
    val timestamp: Long,
    val filename: String?,
    val folder: String,
    val size: Long?,
    val percent: Double,
    val speed: Double?,
    val eta: String?,
    val error: String?,
) {
    val isActive: Boolean
        get() = status != "finished" && status != "error" && status != "canceled" && status != "cancelled"

    /**
     * MeTube's own vocabulary: preparing, scheduled, queued, downloading,
     * postprocessing, finished, error. Only 'finished' with a filename can be copied —
     * audio spends seconds in postprocessing with no file yet.
     */
    val isFinished: Boolean
        get() = status == "finished" && !filename.isNullOrBlank()

    val statusLabel: String
        get() = when (status) {
            "preparing" -> "Preparing"
            "queued", "pending", "scheduled" -> "Queued"
            "downloading" -> "Downloading"
            "postprocessing" -> "Converting"
            "paused" -> "Paused"
            "finished" -> "Finished"
            "error" -> "Failed"
            else -> status.replaceFirstChar { it.uppercase() }
        }

    val typeLabel: String
        get() = when (type) {
            "audio" -> "Music"
            "video" -> "Video"
            "captions" -> "Captions"
            "thumbnail" -> "Thumbnail"
            else -> type.replaceFirstChar { it.uppercase() }
        }

    /**
     * MeTube keys its queue/pending/completed collections by `info.url`
     * (`PersistentQueue.put`: `key = value.info.url`), so delete and cancel must
     * send this, not [id]. Sending the video id comes back "non-existent download".
     */
    val key: String
        get() = url.takeIf { it.isNotBlank() } ?: id
}

/** MeTube reports timestamps in nanoseconds; older builds used milliseconds. */
fun normalizeTimestamp(raw: Long): Long = when {
    raw <= 0L -> 0L
    raw > 100_000_000_000_000_000L -> raw / 1_000_000L   // ns  (~1.8e18 today)
    raw > 100_000_000_000_000L -> raw / 1_000L           // µs
    else -> raw                                          // ms
}

data class History(
    val queue: List<DlItem> = emptyList(),
    val pending: List<DlItem> = emptyList(),
    val done: List<DlItem> = emptyList(),
) {
    val active: List<DlItem> get() = queue + pending
    val hasActive: Boolean get() = active.isNotEmpty()

    companion object {
        val EMPTY = History()
    }
}

object Json {
    fun parseHistory(text: String): History {
        val root = JSONObject(text)
        return History(
            queue = items(root.optJSONArray("queue")),
            pending = items(root.optJSONArray("pending")),
            done = items(root.optJSONArray("done")).sortedByDescending { it.timestamp },
        )
    }

    private fun items(arr: JSONArray?): List<DlItem> {
        if (arr == null) return emptyList()
        val out = ArrayList<DlItem>(arr.length())
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)?.let { out.add(item(it)) }
        }
        return out
    }

    fun item(o: JSONObject): DlItem {
        val num = { key: String ->
            if (!o.has(key) || o.isNull(key)) null else o.optDouble(key, Double.NaN).takeUnless { it.isNaN() }
        }
        val str = { key: String ->
            o.optString(key).takeIf { it.isNotBlank() && it != "null" }
        }
        return DlItem(
            id = o.optString("id"),
            title = str("title") ?: o.optString("url"),
            url = o.optString("url"),
            type = str("download_type") ?: "video",
            format = str("format") ?: "",
            quality = str("quality") ?: "",
            status = str("status") ?: "pending",
            timestamp = normalizeTimestamp(o.optLong("timestamp")),
            filename = str("filename"),
            folder = o.optString("folder"),
            size = if (o.has("size") && !o.isNull("size")) o.optLong("size") else null,
            percent = (num("percent") ?: 0.0).coerceIn(0.0, 100.0),
            speed = num("speed")?.takeIf { it > 0 },
            eta = str("eta"),
            error = str("error"),
        )
    }
}
