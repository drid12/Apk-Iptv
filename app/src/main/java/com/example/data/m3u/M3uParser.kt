package com.example.data.m3u

data class ParsedChannel(
    val name: String,
    val streamUrl: String,
    val groupTitle: String,
    val logoUrl: String?,
    val tvgId: String?
)

object M3uParser {

    private val attrRegex = Regex("""([a-zA-Z0-9_-]+)="([^"]*)"""")

    fun parse(rawContent: String, defaultGroup: String = "General"): List<ParsedChannel> {
        val results = mutableListOf<ParsedChannel>()
        val lines = rawContent.lineSequence()

        var pendingName: String? = null
        var pendingGroup: String? = null
        var pendingLogo: String? = null
        var pendingTvgId: String? = null

        for (rawLine in lines) {
            val line = rawLine.trim().trimStart('\uFEFF')
            if (line.isEmpty()) continue

            when {
                line.startsWith("#EXTM3U", ignoreCase = true) -> {
                    continue
                }
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val attrs = mutableMapOf<String, String>()
                    attrRegex.findAll(line).forEach { match ->
                        val key = match.groupValues[1].lowercase()
                        val value = match.groupValues[2].trim()
                        if (value.isNotEmpty()) {
                            attrs[key] = value
                        }
                    }

                    val commaIndex = line.lastIndexOf(',')
                    val titleAfterComma = if (commaIndex != -1 && commaIndex + 1 < line.length) {
                        line.substring(commaIndex + 1).trim()
                    } else {
                        ""
                    }

                    pendingName = titleAfterComma.ifBlank { attrs["tvg-name"] }
                    pendingGroup = attrs["group-title"]
                    pendingLogo = attrs["tvg-logo"]
                    pendingTvgId = attrs["tvg-id"]
                }
                line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                    val grp = line.substringAfter(':', "").trim()
                    if (grp.isNotEmpty()) {
                        pendingGroup = grp
                    }
                }
                line.startsWith("#") -> {
                    // Other directive like #EXTVLCOPT or comment
                    continue
                }
                isSupportedStreamUri(line) -> {
                    val resolvedName = pendingName?.takeIf { it.isNotBlank() }
                        ?: deriveNameFromUrl(line)
                    val resolvedGroup = pendingGroup?.takeIf { it.isNotBlank() }
                        ?: defaultGroup

                    results.add(
                        ParsedChannel(
                            name = resolvedName,
                            streamUrl = line,
                            groupTitle = resolvedGroup,
                            logoUrl = pendingLogo,
                            tvgId = pendingTvgId
                        )
                    )
                    pendingName = null
                    pendingGroup = null
                    pendingLogo = null
                    pendingTvgId = null
                }
            }
        }
        return results
    }

    fun isSupportedStreamUri(uri: String): Boolean {
        val lower = uri.lowercase()
        return lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("rtsp://") ||
            lower.startsWith("rtmp://")
    }

    private fun deriveNameFromUrl(url: String): String {
        val cleaned = url.substringBefore('?').substringAfterLast('/')
        return cleaned.substringBeforeLast('.').ifBlank { "Stream Channel" }
    }
}
