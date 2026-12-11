package cc.tngg.metube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareParserTest {

    @Test
    fun pullsUrlOutOfYouTubeMusicShareText() {
        val shared = "Wrong Side of the Track https://music.youtube.com/watch?v=3MrdBvEBfE0&si=abc123"
        assertEquals(
            "https://music.youtube.com/watch?v=3MrdBvEBfE0&si=abc123",
            ShareParser.firstUrl(shared),
        )
    }

    @Test
    fun handlesPlainUrlWithTrailingPunctuation() {
        assertEquals("https://youtu.be/dQw4w9WgXcQ", ShareParser.firstUrl("https://youtu.be/dQw4w9WgXcQ."))
        assertEquals("https://youtu.be/dQw4w9WgXcQ", ShareParser.firstUrl("(https://youtu.be/dQw4w9WgXcQ)"))
    }

    @Test
    fun keepsQueryStringsIntact() {
        val url = "https://www.youtube.com/playlist?list=PL123&si=x"
        assertEquals(url, ShareParser.firstUrl("listen: $url"))
    }

    @Test
    fun returnsNullWhenThereIsNoLink() {
        assertNull(ShareParser.firstUrl("no link here"))
        assertNull(ShareParser.firstUrl(""))
        assertNull(ShareParser.firstUrl(null))
        assertNull(ShareParser.firstUrl("ftp://example.com/file"))
    }

    @Test
    fun bodyCarriesRequiredMeTubeFields() {
        val st = OptionsState(Settings(audioFormat = "flac"))
        val audio = st.body("https://youtu.be/x", autoStart = true)
        assertEquals(true, audio.contains("\"download_type\":\"audio\""))
        assertEquals(true, audio.contains("\"quality\":\"best\""))
        assertEquals(true, audio.contains("\"format\":\"flac\""))

        st.type = "video"
        st.videoQuality = "1080"
        val video = st.body("https://youtu.be/x", autoStart = false)
        assertEquals(true, video.contains("\"quality\":\"1080\""))
        assertEquals(true, video.contains("\"auto_start\":false"))
    }

    @Test
    fun foldersAreKeptPerType() {
        val st = OptionsState(Settings(audioFolder = "Music", videoFolder = "Videos"))
        assertEquals("Music", st.folder)

        st.type = "video"
        assertEquals("Videos", st.folder)
        st.setFolder("Films")
        assertEquals("Films", st.videoFolder)
        assertEquals(true, st.body("https://youtu.be/x", true).contains("\"folder\":\"Films\""))

        st.type = "audio"
        assertEquals("Music", st.folder)
        st.setFolder("Albums")
        assertEquals(true, st.body("https://youtu.be/x", true).contains("\"folder\":\"Albums\""))
        assertEquals("Films", st.videoFolder)
    }

    @Test
    fun parsesHistoryPayload() {
        val json = """
            {"done":[{"id":"a","title":"Track","url":"u","download_type":"audio",
            "format":"flac","quality":"best","status":"finished","timestamp":10,
            "filename":"Music/a.flac","size":1234567}],
            "queue":[{"id":"b","title":"Running","url":"u2","status":"downloading",
            "percent":42.5,"speed":1048576,"eta":"00:12"}],"pending":[]}
        """.trimIndent()
        val h = Json.parseHistory(json)
        assertEquals(1, h.done.size)
        assertEquals("Music/a.flac", h.done[0].filename)
        assertEquals(1, h.active.size)
        assertEquals(42.5, h.active[0].percent, 0.01)
        assertEquals("00:12", h.active[0].eta)
    }

    /** MeTube keys its queues by url; deleting by the video id fails on the server. */
    @Test
    fun queueKeyIsTheUrlNotTheVideoId() {
        val json = """
            {"done":[{"id":"JWxoRY7AFSw","url":"https://www.youtube.com/watch?v=JWxoRY7AFSw",
            "title":"t","status":"finished","timestamp":1797025280589870163,"filename":"a.mp3"}],
            "queue":[],"pending":[]}
        """.trimIndent()
        val item = Json.parseHistory(json).done.single()
        assertEquals("https://www.youtube.com/watch?v=JWxoRY7AFSw", item.key)
        assertEquals("JWxoRY7AFSw", item.id)
    }

    @Test
    fun intermediateStatusesAreNotFinished() {
        fun item(status: String, filename: String?) = DlItem(
            id = "x", title = "t", url = "u", type = "audio", format = "mp3", quality = "best",
            status = status, timestamp = 0, filename = filename, folder = "", size = null,
            percent = 0.0, speed = null, eta = null, error = null,
        )

        // Copy may only start on a finished row that actually has a file.
        assertFalse(item("postprocessing", null).isFinished)
        assertFalse(item("preparing", null).isFinished)
        assertFalse(item("scheduled", null).isFinished)
        assertFalse(item("finished", null).isFinished)
        assertTrue(item("finished", "a.mp3").isFinished)

        // …and every non-terminal state has to keep the poller waiting.
        assertTrue(item("postprocessing", null).isActive)
        assertTrue(item("preparing", null).isActive)
        assertFalse(item("finished", "a.mp3").isActive)
        assertFalse(item("error", null).isActive)
    }

    @Test
    fun nanosecondTimestampsBecomeMilliseconds() {
        assertEquals(1797025280589L, normalizeTimestamp(1797025280589870163L))
        assertEquals(1797025280589L, normalizeTimestamp(1797025280589000L))
        assertEquals(1797025280589L, normalizeTimestamp(1797025280589L))

        val json = """
            {"done":[{"id":"x","url":"u","title":"t","status":"finished",
            "timestamp":1797025280589870163,"filename":"a.mp3"}],"queue":[],"pending":[]}
        """.trimIndent()
        // Under a year's worth of drift, and age formatting stays sane.
        assertTrue(Json.parseHistory(json).done.single().timestamp in 1_600_000_000_000L..2_000_000_000_000L)
    }
}
