package net.noblesite.captainslog.wear.shared

object LogTextCleaner {
    private val commandPhrases = listOf(
        Regex("\\bcomputer\\s+end\\s+log\\b", RegexOption.IGNORE_CASE),
        Regex("\\bcaptain\\s+end\\s+log\\b", RegexOption.IGNORE_CASE),
        Regex("\\bend\\s+captain(?:['’]?s)?\\s+log\\b", RegexOption.IGNORE_CASE),
        Regex("\\bend\\s+log\\b", RegexOption.IGNORE_CASE),
    )

    fun clean(rawText: String): String {
        return commandPhrases
            .fold(rawText) { text, command -> command.replace(text, "") }
            .replace(Regex("\\s+([,.!?])"), "$1")
            .replace(Regex("\\s{2,}"), " ")
            .trim(' ', '\n', '\t', '.', ',', ';', ':')
    }
}
