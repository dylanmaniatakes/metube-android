package cc.tngg.metube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesTest {

    // Shape of api.github.com/repos/<owner>/<repo>/releases/latest, trimmed.
    private val sample = """
        {
          "tag_name": "v1.3.0",
          "name": "MeTube Android 1.3.0",
          "html_url": "https://github.com/dylanmaniatakes/metube-android/releases/tag/v1.3.0",
          "body": "- per-type folders\n- save to phone",
          "assets": [
            {"name": "notes.txt", "browser_download_url": "https://example.com/notes.txt"},
            {"name": "MeTube-1.3.0.apk", "browser_download_url": "https://example.com/MeTube-1.3.0.apk"}
          ]
        }
    """.trimIndent()

    @Test
    fun parsesTheLatestRelease() {
        val release = Updates.parse(sample)!!
        assertEquals("v1.3.0", release.tag)
        assertEquals("MeTube Android 1.3.0", release.name)
        assertEquals("https://github.com/dylanmaniatakes/metube-android/releases/tag/v1.3.0", release.pageUrl)
        assertTrue(release.notes.contains("save to phone"))
    }

    @Test
    fun picksTheApkAssetNotTheFirstAsset() {
        assertEquals("https://example.com/MeTube-1.3.0.apk", Updates.parse(sample)!!.apkUrl)
    }

    @Test
    fun releaseWithoutAnApkStillHasAPage() {
        val json = """{"tag_name":"v9","html_url":"https://example.com/r","assets":[]}"""
        val release = Updates.parse(json)!!
        assertNull(release.apkUrl)
        assertEquals("https://example.com/r", release.pageUrl)
    }

    @Test
    fun garbageIsNotARelease() {
        assertNull(Updates.parse("{}"))
        assertNull(Updates.parse("not json"))
    }

    @Test
    fun comparesVersionsNumerically() {
        assertTrue(Updates.isNewer("v1.3.0", "1.2.0"))
        assertTrue(Updates.isNewer("1.10.0", "1.9.9"))
        assertTrue(Updates.isNewer("2.0", "1.9.9"))
        assertFalse(Updates.isNewer("v1.2.0", "1.2.0"))
        assertFalse(Updates.isNewer("1.1.9", "1.2.0"))
        assertFalse(Updates.isNewer("v1.2.0-beta", "1.2.0"))
    }

    /** Verbatim response captured from api.github.com for this repo's v1.2.0 release. */
    @Test
    fun parsesTheRealGitHubPayload() {
        val json = javaClass.classLoader!!.getResourceAsStream("github_latest.json")!!
            .bufferedReader().readText()
        val release = Updates.parse(json)!!
        assertEquals("v1.2.0", release.tag)
        assertEquals("https://github.com/dylanmaniatakes/metube-android/releases/tag/v1.2.0", release.pageUrl)
        assertTrue(release.apkUrl!!.endsWith("MeTube-Android-1.2.0.apk"))
        assertTrue(release.notes.isNotBlank())

        // Installed 1.2.0 is current; an older install would be offered the update.
        assertFalse(Updates.isNewer(release.tag, "1.2.0"))
        assertTrue(Updates.isNewer(release.tag, "1.1.0"))
    }
}
