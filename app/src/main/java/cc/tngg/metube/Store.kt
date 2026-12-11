package cc.tngg.metube

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Everything the user can configure. Defaults point at the homelab instance and
 * at the music-first preset Dylan actually uses (FLAC with cover art).
 */
data class Settings(
    val baseUrl: String = "https://metube.tngg.cc",
    val username: String = "",
    val password: String = "",
    val defaultType: String = "audio",
    val audioFormat: String = "flac",
    val audioTags: String = "with_cover",
    val videoFormat: String = "mp4",
    val videoQuality: String = "best",
    val folder: String = "",
    val namePrefix: String = "",
    val autoStart: Boolean = true,
    val quickShare: Boolean = false,
)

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
        return Settings(
            baseUrl = prefs.getString("baseUrl", d.baseUrl) ?: d.baseUrl,
            username = prefs.getString("username", d.username) ?: d.username,
            password = prefs.getString("password", d.password) ?: d.password,
            defaultType = prefs.getString("defaultType", d.defaultType) ?: d.defaultType,
            audioFormat = prefs.getString("audioFormat", d.audioFormat) ?: d.audioFormat,
            audioTags = prefs.getString("audioTags", d.audioTags) ?: d.audioTags,
            videoFormat = prefs.getString("videoFormat", d.videoFormat) ?: d.videoFormat,
            videoQuality = prefs.getString("videoQuality", d.videoQuality) ?: d.videoQuality,
            folder = prefs.getString("folder", d.folder) ?: d.folder,
            namePrefix = prefs.getString("namePrefix", d.namePrefix) ?: d.namePrefix,
            autoStart = prefs.getBoolean("autoStart", d.autoStart),
            quickShare = prefs.getBoolean("quickShare", d.quickShare),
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
            .putString("folder", s.folder)
            .putString("namePrefix", s.namePrefix)
            .putBoolean("autoStart", s.autoStart)
            .putBoolean("quickShare", s.quickShare)
            .apply()
        settings.value = s
    }
}
