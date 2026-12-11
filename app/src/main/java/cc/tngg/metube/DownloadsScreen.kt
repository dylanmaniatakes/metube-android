package cc.tngg.metube

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun DownloadsScreen(notify: (String) -> Unit) {
    val settings by Store.settings.collectAsState()
    val update by Updates.available.collectAsState()
    var hist by remember { mutableStateOf(History.EMPTY) }
    var error by remember { mutableStateOf<String?>(null) }
    var loadedOnce by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<DlItem?>(null) }
    var pullItem by remember { mutableStateOf<DlItem?>(null) }
    var pullDelete by remember { mutableStateOf(Store.settings.value.deleteAfterCopy) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    suspend fun refresh() {
        Api.get(settings, "/history").fold(
            onSuccess = {
                hist = Json.parseHistory(it)
                error = null
                loadedOnce = true
            },
            onFailure = { error = it.message ?: "Connection failed" },
        )
    }

    LaunchedEffect(settings) {
        while (true) {
            refresh()
            delay(if (hist.hasActive) 1500L else 5000L)
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "header") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Downloads",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        val sub = when {
                            error != null -> "Can't reach ${Api.baseUrl(settings)}"
                            !loadedOnce -> "Connecting…"
                            else -> "${hist.active.size} active · ${hist.done.size} finished"
                        }
                        Text(
                            sub,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (error != null) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { scope.launch { refresh() } }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                    }
                }
            }

            if (error != null) {
                item(key = "error") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Cannot reach MeTube", fontWeight = FontWeight.SemiBold)
                            Text(
                                error ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "Check the server URL in Settings. If you are away from home, the VPN has to be connected.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            update?.let { release ->
                item(key = "update") {
                    Surface(
                        onClick = { openUrl(context, release.pageUrl) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Update ${release.tag} available",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    "Tap to see what changed",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            Icon(
                                painterResource(R.drawable.ic_open_in_new),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }

            val active = hist.active
            if (active.isNotEmpty()) {
                item(key = "active-label") { SectionLabel("In progress") }
                items(active, key = { "a" + it.id }) { item ->
                    ActiveCard(item) {
                        scope.launch {
                            Api.removeQueued(settings, listOf(item.key))
                                .onFailure { notify("Cancel failed: ${it.message}") }
                            refresh()
                        }
                    }
                }
            }

            item(key = "done-label") { SectionLabel("Library  ·  ${hist.done.size}") }

            if (hist.done.isEmpty() && loadedOnce) {
                item(key = "empty") {
                    Text(
                        "Nothing downloaded yet. Share a link from YouTube or YouTube Music and pick MeTube.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            }

            items(hist.done, key = { "d" + it.id }) { item ->
                DoneCard(
                    item = item,
                    onCopy = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("MeTube", item.url))
                        notify("Link copied")
                    },
                    onOpen = {
                        val url = item.filename?.let { Api.fileUrl(settings, it) } ?: item.url
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
                            .onFailure { notify("No app can open that link") }
                    },
                    onDelete = { confirmDelete = item },
                    onPull = { pullItem = item },
                )
            }
        }

        if (!loadedOnce && error == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
    }

    val victim = confirmDelete
    if (victim != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete file?") },
            text = { Text("This removes \"${victim.title}\" from history and deletes the file on the server.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = null
                    scope.launch {
                        Api.deleteDone(settings, listOf(victim.key))
                            .onSuccess { notify("Deleted") }
                            .onFailure { notify("Delete failed: ${it.message}") }
                        refresh()
                    }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Keep") }
            },
        )
    }

    val pull = pullItem
    if (pull != null) {
        AlertDialog(
            onDismissRequest = { pullItem = null },
            title = { Text("Save to phone?") },
            text = {
                Column {
                    Text("\"${pull.title}\" will be copied into this phone's media library.")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = pullDelete, onCheckedChange = { pullDelete = it })
                        Text(
                            "Delete it from the server once the copy is verified",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pullItem = null
                    (context as? android.app.Activity)?.let { requestNotificationPermission(it) }
                    PhoneFetchService.startForItems(context, listOf(pull.key), pullDelete)
                    notify("Copying to your phone…")
                }) { Text("Copy") }
            },
            dismissButton = {
                TextButton(onClick = { pullItem = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
    )
}

@Composable
private fun ActiveCard(item: DlItem, onCancel: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${item.typeLabel} · ${item.status.replaceFirstChar { it.uppercase() }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onCancel, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Clear, contentDescription = "Cancel", modifier = Modifier.size(18.dp))
                }
            }
            LinearProgressIndicator(
                progress = { (item.percent / 100.0).toFloat() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp),
            )
            Row {
                Text(
                    "${item.percent.toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                val bits = listOfNotNull(
                    speed(item.speed).takeIf { it.isNotBlank() },
                    item.eta?.takeIf { it.isNotBlank() }?.let { "ETA $it" },
                )
                Text(
                    bits.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DoneCard(
    item: DlItem,
    onCopy: () -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    onPull: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = listOfNotNull(
                    item.typeLabel,
                    item.format.uppercase().takeIf { it.isNotBlank() },
                    bytes(item.size).takeIf { it.isNotBlank() },
                    ago(item.timestamp).takeIf { it.isNotBlank() },
                    item.error?.let { "failed" },
                )
                Text(
                    meta.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (item.error != null) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Actions")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Copy source link") },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_content_copy), null) },
                        onClick = { menu = false; onCopy() },
                    )
                    if (item.filename != null) {
                        DropdownMenuItem(
                            text = { Text("Open / download file") },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_open_in_new), null) },
                            onClick = { menu = false; onOpen() },
                        )
                        DropdownMenuItem(
                            text = { Text("Save to phone…") },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_phone_android), null) },
                            onClick = { menu = false; onPull() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Delete file") },
                        leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
                        onClick = { menu = false; onDelete() },
                    )
                }
            }
        }
    }
}
