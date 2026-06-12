package net.noblesite.captainslog.wear.shared

object LogTextCleaner {
    private val commandPhrases = listOf(
        endCommandRegex("\\bcomputer\\s+(?:end|and)\\s+log\\b"),
        endCommandRegex("\\bcapt(?:ain|in)(?:['’]?s)?\\s+(?:end|and)\\s+log\\b"),
        endCommandRegex("\\b(?:end|and)\\s+capt(?:ain|in)(?:['’]?s)?\\s+log\\b"),
        endCommandRegex("\\bend\\s+log\\b"),
    )

    fun clean(rawText: String): String {
        return commandPhrases
            .fold(rawText) { text, command -> command.replace(text, "") }
            .replace(Regex("\\s+([,.!?])"), "$1")
            .replace(Regex("\\s{2,}"), " ")
            .trim(' ', '\n', '\t', '.', ',', ';', ':')
    }

    private fun endCommandRegex(pattern: String): Regex {
        return Regex(
            "(?:$pattern)\\s*(?:[.!?,;:]\\s*)?$",
            RegexOption.IGNORE_CASE,
        )
    }
}
