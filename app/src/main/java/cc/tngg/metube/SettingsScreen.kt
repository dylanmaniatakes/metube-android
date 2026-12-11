package cc.tngg.metube

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun SettingsScreen(notify: (String) -> Unit) {
    var s by remember { mutableStateOf(Store.settings.value) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    var updateStatus by remember { mutableStateOf<String?>(null) }
    var updateFound by remember { mutableStateOf<Release?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            "Settings",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
        )

        OutlinedTextField(
            value = s.baseUrl,
            onValueChange = { s = s.copy(baseUrl = it) },
            label = { Text("Server URL") },
            placeholder = { Text("https://metube.example.com") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = s.username,
                onValueChange = { s = s.copy(username = it) },
                label = { Text("Username") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = s.password,
                onValueChange = { s = s.copy(password = it) },
                label = { Text("Password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            "Only needed if MeTube sits behind a password prompt.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        Text("Defaults", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

        Text("Download as", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ChipRow(TYPES, s.defaultType) { s = s.copy(defaultType = it) }

        Text("Music format", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ChipRow(AUDIO_FORMATS, s.audioFormat) { s = s.copy(audioFormat = it) }

        Text("Music tags", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ChipRow(AUDIO_TAGS, s.audioTags) { s = s.copy(audioTags = it) }

        Text("Video quality", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ChipRow(VIDEO_QUALITIES, s.videoQuality) { s = s.copy(videoQuality = it) }

        Text("Video container", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ChipRow(VIDEO_FORMATS, s.videoFormat) { s = s.copy(videoFormat = it) }

        OutlinedTextField(
            value = s.audioFolder,
            onValueChange = { s = s.copy(audioFolder = it) },
            label = { Text("Music subfolder (blank = server root)") },
            placeholder = { Text("Music") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = s.videoFolder,
            onValueChange = { s = s.copy(videoFolder = it) },
            label = { Text("Video subfolder (blank = server root)") },
            placeholder = { Text("Videos") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        ToggleRow(
            title = "Start downloads immediately",
            desc = "Off queues them in MeTube without starting.",
            checked = s.autoStart,
            onChange = { s = s.copy(autoStart = it) },
        )
        ToggleRow(
            title = "Skip the share sheet",
            desc = "Sharing a link downloads it straight away with the defaults above.",
            checked = s.quickShare,
            onChange = { s = s.copy(quickShare = it) },
        )
        ToggleRow(
            title = "Save to phone by default",
            desc = "Pre-selects copying the finished file onto this device.",
            checked = s.saveToPhone,
            onChange = { s = s.copy(saveToPhone = it) },
        )
        ToggleRow(
            title = "Delete from server after copying",
            desc = "Only once the copy on the phone is verified against the server's byte count.",
            checked = s.deleteAfterCopy,
            onChange = { s = s.copy(deleteAfterCopy = it) },
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    Store.save(s)
                    notify("Saved")
                },
                modifier = Modifier.weight(1f),
            ) { Text("Save") }

            OutlinedButton(
                onClick = {
                    testing = true
                    testResult = null
                    scope.launch {
                        Api.get(s.copy(baseUrl = s.baseUrl.trim()), "/version").fold(
                            onSuccess = { body ->
                                val o = JSONObject(body)
                                testResult = "Connected — MeTube ${o.optString("version")} · yt-dlp ${o.optString("yt-dlp")}"
                            },
                            onFailure = { testResult = "Failed: ${it.message}" },
                        )
                        testing = false
                    }
                },
                enabled = !testing,
                modifier = Modifier.weight(1f),
            ) { Text(if (testing) "Testing…" else "Test") }
        }

        testResult?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = if (it.startsWith("Connected")) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.error,
            )
        }

        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        Text("Updates", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
            "Version ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        ToggleRow(
            title = "Check on launch",
            desc = "Looks for a newer release on GitHub when the app opens.",
            checked = s.checkUpdates,
            onChange = {
                s = s.copy(checkUpdates = it)
                Store.save(s)
            },
        )

        OutlinedButton(
            onClick = {
                checking = true
                updateStatus = null
                updateFound = null
                scope.launch {
                    Updates.check(BuildConfig.VERSION_NAME).fold(
                        onSuccess = { release ->
                            updateFound = release
                            Updates.available.value = release
                            updateStatus = if (release == null) {
                                "You're on the latest version."
                            } else null
                        },
                        onFailure = { updateStatus = "Couldn't check: ${it.message}" },
                    )
                    checking = false
                }
            },
            enabled = !checking,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (checking) "Checking…" else "Check for updates now")
        }

        updateStatus?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        updateFound?.let { release ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "${release.tag} is available",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    release.notes
                        .lines()
                        .filter { it.isNotBlank() }
                        .take(6)
                        .forEach {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { openUrl(context, release.apkUrl ?: release.pageUrl) },
                            modifier = Modifier.weight(1f),
                        ) { Text("Download") }
                        OutlinedButton(
                            onClick = { openUrl(context, release.pageUrl) },
                            modifier = Modifier.weight(1f),
                        ) { Text("Release page") }
                    }
                }
            }
        }

        Text(
            "MeTube Android ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

@Composable
private fun ToggleRow(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
