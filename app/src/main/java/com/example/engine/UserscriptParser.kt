package com.example.engine

import com.example.data.model.ExtensionEntity

object UserscriptParser {

    fun parseUserScript(source: String): ExtensionEntity {
        val headerRegex = Regex("""//\s*==UserScript==([\s\S]*?)//\s*==/UserScript==""")
        val match = headerRegex.find(source)
        var name = "Custom Userscript"
        var namespace = "user.script"
        var version = "1.0.0"
        var description = "Imported custom userscript"
        var runAt = "document-end"
        val matches = mutableListOf<String>()
        val excludes = mutableListOf<String>()
        val grants = mutableListOf<String>()

        if (match != null) {
            val block = match.groupValues[1]
            val metaLine = Regex("""//\s*@(\S+)\s+(.+)""")
            block.lines().forEach { line ->
                val m = metaLine.find(line.trim()) ?: return@forEach
                val key = m.groupValues[1].lowercase()
                val value = m.groupValues[2].trim()
                when (key) {
                    "name" -> name = value
                    "namespace" -> namespace = value
                    "version" -> version = value
                    "description" -> description = value
                    "run-at" -> runAt = value
                    "match", "include" -> matches.add(value)
                    "exclude" -> excludes.add(value)
                    "grant" -> grants.add(value)
                }
            }
        }

        return ExtensionEntity(
            name = name,
            namespace = namespace,
            version = version,
            description = description,
            iconGlyph = name.take(3).uppercase().ifBlank { "USR" },
            isEnabled = true,
            profileScope = "ALL",
            runAt = if (runAt in listOf("document-start", "document-end", "document-idle")) runAt else "document-end",
            matchPatterns = if (matches.isEmpty()) "*://*/*" else matches.joinToString("\n"),
            excludePatterns = excludes.joinToString("\n"),
            grants = if (grants.isEmpty()) "GM_addStyle,GM_getValue,GM_setValue" else grants.joinToString(","),
            scriptCode = source,
            isBuiltIn = false
        )
    }

    fun matchesUrl(ext: ExtensionEntity, url: String): Boolean {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return false
        val excludes = ext.excludePatterns.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (excludes.any { patternMatches(it, url) }) return false

        val matches = ext.matchPatterns.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (matches.isEmpty()) return true
        return matches.any { patternMatches(it, url) }
    }

    fun appliesToProfile(ext: ExtensionEntity, profileId: Long): Boolean {
        if (!ext.isEnabled) return false
        if (ext.profileScope.equals("ALL", ignoreCase = true) || ext.profileScope.isBlank()) return true
        val ids = ext.profileScope.split(",").mapNotNull { it.trim().toLongOrNull() }
        return profileId in ids
    }

    private fun patternMatches(pattern: String, url: String): Boolean {
        if (pattern == "*://*/*" || pattern == "<all_urls>" || pattern == "*") return true
        val regexStr = buildString {
            append("^")
            pattern.forEach { ch ->
                when (ch) {
                    '*' -> append(".*")
                    '.', '?', '+', '(', ')', '[', ']', '{', '}', '^', '$', '|', '\\' -> {
                        append('\\').append(ch)
                    }
                    else -> append(ch)
                }
            }
            append("$")
        }
        return runCatching { Regex(regexStr, RegexOption.IGNORE_CASE).matches(url) }.getOrDefault(false)
    }
}
