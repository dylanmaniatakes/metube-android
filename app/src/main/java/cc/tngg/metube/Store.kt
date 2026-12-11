package cc.tngg.metube

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Everything the user can configure. The server URL starts blank on purpose:
 * a fresh install has to be pointed at its owner's MeTube before anything works,
 * and nothing here may leak the maintainer's own instance.
 */
data class Settings(
    val baseUrl: String = "",
    val username: String = "",
    val password: String = "",
    val defaultType: String = "audio",
    val audioFormat: String = "mp3",
    val audioTags: String = "with_cover",
    val videoFormat: String = "mp4",
    val videoQuality: String = "best",
    val audioFolder: String = "",
    val videoFolder: String = "",
    val namePrefix: String = "",
    val autoStart: Boolean = true,
    val quickShare: Boolean = false,
    val saveToPhone: Boolean = false,
    val deleteAfterCopy: Boolean = true,
    val checkUpdates: Boolean = true,
) {
    val configured: Boolean get() = baseUrl.isNotBlank()
}

object Store {
    private const val FILE = "metube"
    private lateinit var prefs: SharedPreferences
    val settings = MutableStateFlow(Settings())

    fun init(ctx: Context) {
        prefs = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        settings.value = load()
    }

    private fun load(): Settings {
        val d = Settings()
        // "folder" was one shared value before per-type folders existed.
        val legacyFolder = prefs.getString("folder", null) ?: ""
        return Settings(
            baseUrl = prefs.getString("baseUrl", d.baseUrl) ?: d.baseUrl,
            username = prefs.getString("username", d.username) ?: d.username,
            password = prefs.getString("password", d.password) ?: d.password,
            defaultType = prefs.getString("defaultType", d.defaultType) ?: d.defaultType,
            audioFormat = prefs.getString("audioFormat", d.audioFormat) ?: d.audioFormat,
            audioTags = prefs.getString("audioTags", d.audioTags) ?: d.audioTags,
            videoFormat = prefs.getString("videoFormat", d.videoFormat) ?: d.videoFormat,
            videoQuality = prefs.getString("videoQuality", d.videoQuality) ?: d.videoQuality,
            audioFolder = prefs.getString("audioFolder", legacyFolder) ?: legacyFolder,
            videoFolder = prefs.getString("videoFolder", legacyFolder) ?: legacyFolder,
            namePrefix = prefs.getString("namePrefix", d.namePrefix) ?: d.namePrefix,
            autoStart = prefs.getBoolean("autoStart", d.autoStart),
            quickShare = prefs.getBoolean("quickShare", d.quickShare),
            saveToPhone = prefs.getBoolean("saveToPhone", d.saveToPhone),
            deleteAfterCopy = prefs.getBoolean("deleteAfterCopy", d.deleteAfterCopy),
            checkUpdates = prefs.getBoolean("checkUpdates", d.checkUpdates),
        )
    }

    fun save(s: Settings) {
        prefs.edit()
            .putString("baseUrl", s.baseUrl)
            .putString("username", s.username)
            .putString("password", s.password)
            .putString("defaultType", s.defaultType)
            .putString("audioFormat", s.audioFormat)
            .putString("audioTags", s.audioTags)
            .putString("videoFormat", s.videoFormat)
            .putString("videoQuality", s.videoQuality)
            .putString("audioFolder", s.audioFolder)
            .putString("videoFolder", s.videoFolder)
            .putString("namePrefix", s.namePrefix)
            .putBoolean("autoStart", s.autoStart)
            .putBoolean("quickShare", s.quickShare)
            .putBoolean("saveToPhone", s.saveToPhone)
            .putBoolean("deleteAfterCopy", s.deleteAfterCopy)
            .putBoolean("checkUpdates", s.checkUpdates)
            .apply()
        settings.value = s
    }
}
