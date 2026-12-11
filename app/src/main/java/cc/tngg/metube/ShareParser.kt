package cc.tngg.metube

/**
 * Pulls the first usable URL out of whatever an app puts in EXTRA_TEXT.
 * YouTube and YouTube Music share strings look like:
 *   "Wrong Side of the Track https://music.youtube.com/watch?v=3MrdBvEBfE0&si=..."
 * so the URL is rarely the whole string.
 */
object ShareParser {
    private val urlRegex = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
    private val trailing = charArrayOf('.', ',', ')', ']', '}', '>', '\'', '"', ';', '!')

    fun firstUrl(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val match = urlRegex.find(text) ?: return null
        return trim(match.value)
    }

    fun trim(raw: String): String {
        var s = raw.trim()
        while (s.isNotEmpty() && trailing.contains(s.last())) s = s.dropLast(1)
        return s
    }
}
