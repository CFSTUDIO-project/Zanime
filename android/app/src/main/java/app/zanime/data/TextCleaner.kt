package app.zanime.data

private val lineBreak = Regex("(?i)<br\\s*/?>")
private val spoiler = Regex("~!.*?!~", RegexOption.DOT_MATCHES_ALL)
private val htmlTag = Regex("<[^>]*>")
private val markdownLink = Regex("\\[([^\\]]*)]\\([^)]*\\)")
private val emphasis = Regex("\\*\\*|__|~~~")
private val entity = Regex("&(#x?[0-9a-fA-F]+|[a-zA-Z]+);")
private val blankLines = Regex("\\n{3,}")

private val namedEntities = mapOf(
    "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
    "mdash" to "—", "ndash" to "–", "hellip" to "…",
    "lsquo" to "‘", "rsquo" to "’", "ldquo" to "“", "rdquo" to "”",
)

/** Turns a catalog synopsis (HTML plus some markdown) into plain, spoiler-free text. */
fun cleanDescription(raw: String?): String? {
    if (raw == null) return null
    var text = raw.replace("\r", "").replace("\n", " ")
    text = lineBreak.replace(text, "\n")
    text = spoiler.replace(text, "")
    text = htmlTag.replace(text, "")
    text = markdownLink.replace(text) { it.groupValues[1] }
    text = emphasis.replace(text, "")
    text = entity.replace(text) { match -> decodeEntity(match.groupValues[1]) ?: match.value }
    text = text.lines().joinToString("\n") { it.trim() }
    text = blankLines.replace(text, "\n\n").trim()
    return text.ifBlank { null }
}

private fun decodeEntity(body: String): String? {
    if (!body.startsWith("#")) return namedEntities[body]
    val code = if (body.startsWith("#x") || body.startsWith("#X")) {
        body.drop(2).toIntOrNull(16)
    } else {
        body.drop(1).toIntOrNull()
    } ?: return null
    if (code !in 1..0x10FFFF) return null
    return String(Character.toChars(code))
}
