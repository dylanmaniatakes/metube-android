package cc.tngg.metube

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun AddScreen(notify: (String) -> Unit) {
    val settings by Store.settings.collectAsState()
    val st = remember(settings) { OptionsState(settings) }
    var url by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    fun submit() {
        val clean = ShareParser.firstUrl(url) ?: url.trim()
        if (clean.isBlank()) return
        val body = st.body(clean, settings.autoStart)
        if (st.saveToPhone) {
            (context as? android.app.Activity)?.let { requestNotificationPermission(it) }
            PhoneFetchService.startForAdd(context, body, st.deleteAfterCopy)
            url = ""
            notify("Sent — it will copy to your phone when it finishes")
            return
        }
        busy = true
        scope.launch {
            Api.add(settings, body).fold(
                onSuccess = {
                    url = ""
                    notify("Added to MeTube")
                },
                onFailure = { notify("Failed: ${it.message}") },
            )
            busy = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Add a link",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
        )

        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text("Video, track or playlist URL") },
            minLines = 1,
            maxLines = 3,
            trailingIcon = {
                IconButton(onClick = {
                    clipboard.getText()?.text?.let { url = ShareParser.firstUrl(it) ?: it }
                }) {
                    Icon(painterResource(R.drawable.ic_content_paste), contentDescription = "Paste")
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        OptionsForm(st)

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Save to phone", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Copy the finished file onto this device",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = st.saveToPhone, onCheckedChange = { st.saveToPhone = it })
        }
        if (st.saveToPhone) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = st.deleteAfterCopy, onCheckedChange = { st.deleteAfterCopy = it })
                Text(
                    "Remove it from the server once the copy is verified",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        Button(
            onClick = { submit() },
            enabled = !busy && url.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
        ) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                Text(if (st.saveToPhone) "Send & save to phone" else "Send to MeTube")
            }
        }

        Row {
            Text(
                "Server: ${Api.baseUrl(settings)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
