package cc.tngg.metube

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.util.Locale

// ---------------------------------------------------------------- catalog ----

val TYPES = listOf("audio" to "Music", "video" to "Video")

val AUDIO_FORMATS = listOf(
    "flac" to "FLAC",
    "mp3" to "MP3",
    "m4a" to "M4A",
    "opus" to "Opus",
    "wav" to "WAV",
    "auto" to "Auto",
)

val AUDIO_TAGS = listOf(
    "with_cover" to "Cover art",
    "no_cover" to "Tags, no art",
    "none" to "No tags",
)

val VIDEO_QUALITIES = listOf(
    "best" to "Best",
    "2160" to "2160p",
    "1440" to "1440p",
    "1080" to "1080p",
    "720" to "720p",
    "480" to "480p",
    "360" to "360p",
    "worst" to "Worst",
)

val VIDEO_FORMATS = listOf("mp4" to "MP4", "any" to "Auto", "ios" to "iOS")

// ---------------------------------------------------------------- helpers ----

fun bytes(n: Long?): String {
    if (n == null || n <= 0L) return ""
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var v = n.toDouble()
    var i = 0
    while (v >= 1024 && i < units.lastIndex) {
        v /= 1024
        i++
    }
    return if (i == 0) "$n B" else String.format(Locale.US, "%.1f %s", v, units[i])
}

fun speed(bytesPerSecond: Double?): String {
    if (bytesPerSecond == null || bytesPerSecond <= 0) return ""
    return bytes(bytesPerSecond.toLong()) + "/s"
}

fun ago(timestamp: Long): String {
    if (timestamp <= 0) return ""
    val minutes = (System.currentTimeMillis() - timestamp) / 60_000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "${minutes}m ago"
        minutes < 60 * 24 -> "${minutes / 60}h ago"
        else -> "${minutes / (60 * 24)}d ago"
    }
}

/** Android 13+ hides foreground-service notifications without a runtime grant. */
fun requestNotificationPermission(activity: android.app.Activity) {
    if (android.os.Build.VERSION.SDK_INT < 33) return
    val granted = activity.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED
    if (!granted) {
        activity.requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1001)
    }
}

fun openUrl(context: android.content.Context, url: String) {
    if (url.isBlank()) return
    runCatching {
        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
    }
}

// ------------------------------------------------------------ option form ----

class OptionsState(settings: Settings) {
    var type by mutableStateOf(if (settings.defaultType == "video") "video" else "audio")
    var audioFormat by mutableStateOf(settings.audioFormat)
    var audioTags by mutableStateOf(settings.audioTags)
    var videoQuality by mutableStateOf(settings.videoQuality)
    var videoFormat by mutableStateOf(settings.videoFormat)
    var audioFolder by mutableStateOf(settings.audioFolder)
    var videoFolder by mutableStateOf(settings.videoFolder)
    var prefix by mutableStateOf(settings.namePrefix)
    var saveToPhone by mutableStateOf(settings.saveToPhone)
    var deleteAfterCopy by mutableStateOf(settings.deleteAfterCopy)

    /** Set independently per type, so music can land in /Music and video elsewhere. */
    val folder: String
        get() = if (type == "audio") audioFolder else videoFolder

    fun setFolder(value: String) {
        if (type == "audio") audioFolder = value else videoFolder = value
    }

    /** Body for POST /add. MeTube requires url + download_type + quality. */
    fun body(url: String, autoStart: Boolean): String {
        val o = JSONObject()
        o.put("url", url)
        o.put("download_type", type)
        o.put("quality", if (type == "audio") "best" else videoQuality)
        o.put("format", if (type == "audio") audioFormat else videoFormat)
        o.put("folder", folder.trim())
        o.put("custom_name_prefix", prefix.trim())
        o.put("auto_start", autoStart)
        if (type == "audio") o.put("audio_tags", audioTags) else o.put("codec", "auto")
        return o.toString()
    }
}

@Composable
fun ChipRow(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        items(options) { (id, label) ->
            val sel = id == selected
            Surface(
                onClick = { onSelect(id) },
                shape = RoundedCornerShape(50),
                color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                border = if (sel) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun OptionsForm(st: OptionsState, compact: Boolean = false) {
    var expanded by remember { mutableStateOf(!compact) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        ChipRow(TYPES, st.type) { st.type = it }

        if (st.type == "audio") {
            FieldLabel("Format")
            ChipRow(AUDIO_FORMATS, st.audioFormat) { st.audioFormat = it }
        } else {
            FieldLabel("Quality")
            ChipRow(VIDEO_QUALITIES, st.videoQuality) { st.videoQuality = it }
            FieldLabel("Container")
            ChipRow(VIDEO_FORMATS, st.videoFormat) { st.videoFormat = it }
        }

        if (compact) {
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "Fewer options" else "More options")
            }
        }

        if (expanded) {
            if (st.type == "audio") {
                FieldLabel("Tags")
                ChipRow(AUDIO_TAGS, st.audioTags) { st.audioTags = it }
            }
            OutlinedTextField(
                value = st.folder,
                onValueChange = { st.setFolder(it) },
                label = {
                    Text(
                        if (st.type == "audio") "Music subfolder (blank = server root)"
                        else "Video subfolder (blank = server root)"
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = st.prefix,
                onValueChange = { st.prefix = it },
                label = { Text("Name prefix (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
