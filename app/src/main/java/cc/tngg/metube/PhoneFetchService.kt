package cc.tngg.metube

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.IBinder
import android.provider.MediaStore
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.IOException
import java.util.Locale

/**
 * "Download, then pull to this phone."
 *
 * Adds (or picks up) a MeTube job, waits for it to finish on the server, copies the
 * finished file into the phone's media library, verifies the byte count matches what
 * the server said it was sending, and only then — if asked — removes the copy from the
 * server. The server file is never deleted on an unverified transfer.
 *
 * MeTube keys its queue, pending and completed collections by the item's *url*, not by
 * the `id` in the info payload, so every queue/delete call sends [DlItem.key].
 */
class PhoneFetchService : Service() {

    companion object {
        const val EXTRA_MODE = "mode"
        const val EXTRA_BODY = "body"
        const val EXTRA_IDS = "ids"
        const val EXTRA_DELETE = "delete"

        private const val TAG = "MeTubeFetch"
        private const val MODE_ADD = "add"
        private const val MODE_FETCH = "fetch"
        private const val CHANNEL = "phone_fetch"
        private const val ID_PROGRESS = 41
        private const val ID_RESULT = 42
        private const val MAX_WAIT_MS = 20 * 60 * 1000L

        fun startForAdd(ctx: Context, body: String, deleteAfter: Boolean) {
            ContextCompat.startForegroundService(
                ctx,
                Intent(ctx, PhoneFetchService::class.java)
                    .putExtra(EXTRA_MODE, MODE_ADD)
                    .putExtra(EXTRA_BODY, body)
                    .putExtra(EXTRA_DELETE, deleteAfter),
            )
        }

        fun startForItems(ctx: Context, ids: List<String>, deleteAfter: Boolean) {
            if (ids.isEmpty()) return
            ContextCompat.startForegroundService(
                ctx,
                Intent(ctx, PhoneFetchService::class.java)
                    .putExtra(EXTRA_MODE, MODE_FETCH)
                    .putExtra(EXTRA_IDS, ids.toTypedArray())
                    .putExtra(EXTRA_DELETE, deleteAfter),
            )
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private val nm by lazy { getSystemService(NotificationManager::class.java) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        createChannel()
        startForeground(ID_PROGRESS, progressNotification("Preparing…", "Contacting MeTube"))

        if (job?.isActive == true) {
            postResult("Transfer already running", "Wait for the current one to finish.")
            stopSelf()
            return START_NOT_STICKY
        }

        val mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_ADD
        val body = intent.getStringExtra(EXTRA_BODY)
        val ids = intent.getStringArrayExtra(EXTRA_IDS)?.toList().orEmpty()
        val deleteAfter = intent.getBooleanExtra(EXTRA_DELETE, true)

        job = scope.launch {
            runCatching {
                val settings = Store.settings.value
                if (!settings.configured) throw IOException("No MeTube server configured")
                Log.w(TAG, "start mode=$mode server=${Api.baseUrl(settings)} deleteAfter=$deleteAfter")
                when (mode) {
                    MODE_FETCH -> copyExisting(settings, ids, deleteAfter)
                    else -> copyNew(settings, body ?: throw IOException("Nothing to send"), deleteAfter)
                }
            }.fold(
                onSuccess = {
                    Log.w(TAG, "done: $it")
                    postResult("Saved to phone", it)
                },
                onFailure = {
                    Log.w(TAG, "failed: ${it::class.simpleName} ${it.message}")
                    postResult("Transfer failed", it.message ?: "Unknown error")
                },
            )
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    // ------------------------------------------------------------------ flows

    private suspend fun copyNew(settings: Settings, body: String, deleteAfter: Boolean): String {
        val startedAt = System.currentTimeMillis()
        // A pre-add snapshot lets us spot the new rows. If history cannot be read we
        // still go ahead and match on timestamp instead of failing before the add:
        // a cold VPN would otherwise kill the whole request for nothing.
        val known = knownKeys(settings)
        Log.w(TAG, "known rows=${known?.size ?: -1}")

        val response = Api.add(settings, body)
            .getOrElse { throw IOException("MeTube refused the link: ${it.message}") }
        Log.w(TAG, "add response=${response.take(200)}")
        val addError = runCatching { JSONObject(response) }.getOrNull()
            ?.takeIf { it.optString("status") == "error" }
            ?.optString("msg")
        if (!addError.isNullOrBlank()) throw IOException(addError)

        val deadline = System.currentTimeMillis() + MAX_WAIT_MS
        var lastSeen = -1
        while (System.currentTimeMillis() < deadline) {
            val hist = runCatching { history(settings) }.getOrNull()
            if (hist != null) {
                val fresh = (hist.done + hist.active).filter { item ->
                    if (known != null) item.key !in known else item.timestamp >= startedAt - 5_000
                }
                if (fresh.size != lastSeen) {
                    lastSeen = fresh.size
                    Log.w(TAG, "watching ${fresh.map { "${it.status}:${it.title}" }}")
                }
                fresh.firstOrNull { it.status == "error" }?.let {
                    throw IOException(it.error ?: "MeTube reported an error")
                }
                val working = fresh.filter { !it.isFinished }
                if (fresh.isNotEmpty() && working.isEmpty()) {
                    return copyAll(settings, fresh, deleteAfter)
                }
                val current = working.firstOrNull()
                if (current != null) {
                    val pct = if (current.percent > 0) " · ${current.percent.toInt()}%" else ""
                    updateProgress(current.title, "${current.statusLabel}$pct on the server")
                } else {
                    updateProgress("Waiting for MeTube…", "Resolving the link")
                }
            }
            delay(1500)
        }
        throw IOException("Timed out waiting for the server")
    }

    private suspend fun copyExisting(settings: Settings, ids: List<String>, deleteAfter: Boolean): String {
        if (ids.isEmpty()) throw IOException("Nothing selected")
        val wanted = ids.toSet()
        val deadline = System.currentTimeMillis() + MAX_WAIT_MS
        while (System.currentTimeMillis() < deadline) {
            val hist = history(settings)
            val items = (hist.done + hist.active).filter { it.key in wanted || it.id in wanted }
            if (items.isEmpty()) throw IOException("That download is no longer on the server")
            items.firstOrNull { it.status == "error" }?.let {
                throw IOException(it.error ?: "MeTube reported an error")
            }
            val working = items.filter { !it.isFinished }
            if (working.isEmpty()) return copyAll(settings, items, deleteAfter)
            val current = working.first()
            val pct = if (current.percent > 0) " · ${current.percent.toInt()}%" else ""
            updateProgress(current.title, "${current.statusLabel}$pct on the server")
            delay(1500)
        }
        throw IOException("Timed out waiting for the server")
    }

    private suspend fun copyAll(settings: Settings, items: List<DlItem>, deleteAfter: Boolean): String {
        val files = items.filter { it.isFinished }
        if (files.isEmpty()) {
            val states = items.joinToString { "${it.title.take(24)}=${it.status}/${it.filename ?: "no file"}" }
            throw IOException("Nothing finished to copy yet ($states)")
        }

        var saved = 0
        var deleted = 0
        val problems = mutableListOf<String>()

        files.forEachIndexed { index, item ->
            updateProgress("Copying ${index + 1} of ${files.size}", item.title)
            val error = runCatching {
                copyOne(settings, item) { written ->
                    updateProgress(
                        "Copying ${index + 1} of ${files.size}",
                        "${bytes(written)} · ${item.title}",
                    )
                }
            }.getOrElse { it.message ?: "copy failed" }

            if (error != null) {
                Log.w(TAG, "copy failed for ${item.key}: $error")
                problems += "${item.title}: $error"
                return@forEachIndexed
            }
            saved++

            if (deleteAfter) {
                val deleteError = removeOnServer(settings, item)
                if (deleteError == null) deleted++ else problems += "${item.title}: $deleteError"
            }
        }

        return when {
            saved == 0 -> throw IOException(problems.firstOrNull() ?: "Copy failed")
            problems.isEmpty() && deleteAfter && deleted == saved ->
                "Saved $saved file(s); removed from the server"
            problems.isEmpty() && deleteAfter ->
                "Saved $saved file(s); the server did not confirm removal"
            problems.isEmpty() -> "Saved $saved file(s) to your phone"
            else -> "Saved $saved, ${problems.size} problem(s): ${problems.first()}"
        }
    }

    /**
     * MeTube's /delete is keyed by the item *url* (its queues are keyed by
     * `value.info.url`), and it only unlinks files when DELETE_FILE_ON_TRASHCAN is
     * `true` or `ask` on the server. We send delete_files=true and report whatever
     * comes back instead of assuming success.
     */
    private suspend fun removeOnServer(settings: Settings, item: DlItem): String? {
        val failure = Api.deleteDone(settings, listOf(item.key), deleteFiles = true).exceptionOrNull()
        if (failure != null) {
            Log.w(TAG, "delete rejected for ${item.key}: ${failure.message}")
            return "server refused the delete (${failure.message})"
        }
        return null
    }

    // --------------------------------------------------------------- transfer

    /** Returns null on success, or a human-readable reason. */
    private suspend fun copyOne(settings: Settings, item: DlItem, onBytes: (Long) -> Unit): String? {
        val filename = item.filename ?: return "no filename on the server"
        Api.openDownload(settings, filename).use { response ->
            if (!response.isSuccessful) return "download HTTP ${response.code}"
            val body = response.body ?: return "empty response"

            val displayName = filename.substringAfterLast('/')
            val (collection, relativePath) = destination(item.type)
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeFor(displayName, item.type))
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(collection, values)
                ?: return "could not create $displayName in the media library"

            var written = 0L
            try {
                val stream = contentResolver.openOutputStream(uri)
                    ?: throw IOException("cannot open a destination file")
                stream.use { out ->
                    val input = body.byteStream()
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        written += read
                        onBytes(written)
                    }
                    out.flush()
                }
            } catch (e: Exception) {
                // Roll back our own partial copy; the server file is untouched.
                contentResolver.delete(uri, null, null)
                return "write failed: ${e.message}"
            }

            val expected = body.contentLength().takeIf { it > 0 } ?: item.size ?: -1L
            if (written <= 0 || (expected > 0 && written != expected)) {
                contentResolver.delete(uri, null, null)
                return "size mismatch (got $written of $expected bytes)"
            }

            val publish = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            contentResolver.update(uri, publish, null, null)
            return null
        }
    }

    private fun destination(type: String): Pair<Uri, String> = when (type) {
        "video" -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
            "${Environment.DIRECTORY_MOVIES}/MeTube"
        "audio" -> MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
            "${Environment.DIRECTORY_MUSIC}/MeTube"
        else -> MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
            "${Environment.DIRECTORY_DOWNLOADS}/MeTube"
    }

    private fun mimeFor(name: String, type: String): String =
        when (name.substringAfterLast('.', "").lowercase(Locale.US)) {
            "flac" -> "audio/flac"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "opus", "ogg" -> "audio/ogg"
            "wav" -> "audio/x-wav"
            "mp4" -> "video/mp4"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "srt", "vtt" -> "text/plain"
            else -> if (type == "video") "video/mp4" else "application/octet-stream"
        }

    private suspend fun history(settings: Settings): History {
        val raw = Api.get(settings, "/history").getOrElse {
            throw IOException("Cannot reach ${Api.baseUrl(settings)} — ${it.message}")
        }
        return Json.parseHistory(raw)
    }

    /** Null when the server could not be read at all, so the caller can fall back. */
    private suspend fun knownKeys(settings: Settings): Set<String>? {
        repeat(3) { attempt ->
            Api.get(settings, "/history").getOrNull()?.let { raw ->
                runCatching { Json.parseHistory(raw) }.getOrNull()?.let { hist ->
                    return (hist.done + hist.active).map { it.key }.toSet()
                }
            }
            if (attempt < 2) delay(1200L * (attempt + 1))
        }
        Log.w(TAG, "could not snapshot history before the add")
        return null
    }

    // ------------------------------------------------------------ notification

    private fun createChannel() {
        val channel = NotificationChannel(CHANNEL, "Phone transfers", NotificationManager.IMPORTANCE_LOW)
        channel.description = "Copying finished MeTube downloads to this device"
        nm.createNotificationChannel(channel)
    }

    private fun progressNotification(title: String, text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setProgress(0, 0, true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()

    private fun updateProgress(title: String, text: String) {
        runCatching { nm.notify(ID_PROGRESS, progressNotification(title, text)) }
    }

    private fun postResult(title: String, text: String) {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        runCatching { nm.notify(ID_RESULT, notification) }
    }
}
