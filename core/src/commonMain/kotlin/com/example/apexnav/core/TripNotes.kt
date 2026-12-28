package com.example.apexnav.core

/**
 * A place that shuts before (or just as) you'd get there. ApexNav already knows both halves, the
 * place's "Open · Closes 5 pm" line and the arrival time, and this puts them together.
 */
object ClosingCheck {
    /** [closes]: the closing time as the place's own line writes it. [before]: already shut on arriving (else it shuts within 15 minutes after). */
    data class Warning(val closes: String, val before: Boolean)

    private val re = Regex("""closes(?:\s+soon)?[^0-9a-z]*(?:at\s+)?((\d{1,2})(?:[:.](\d{2}))?\s*(am|pm|a\.m\.|p\.m\.)?|midnight|noon)""", RegexOption.IGNORE_CASE)

    /** The closing time in a status line like "Open · Closes 10 pm" or "Closes soon · 5:30 pm": its words, and minutes after midnight. */
    fun closing(status: String?): Pair<String, Int>? {
        val m = re.find(status ?: return null) ?: return null
        val text = m.groupValues[1].trim()
        when (text.lowercase()) {
            "midnight" -> return text to 24 * 60
            "noon" -> return text to 12 * 60
        }
        var h = m.groupValues[2].toIntOrNull() ?: return null
        val min = m.groupValues[3].toIntOrNull() ?: 0
        val ampm = m.groupValues[4]
        if (ampm.isNotEmpty()) {
            if (h < 1 || h > 12) return null
            h = h % 12 + if (ampm.lowercase().startsWith("p")) 12 else 0
        }
        if (h > 24 || min >= 60) return null
        return text to h * 60 + min
    }

    /**
     * [nowMinutes] is the time now in minutes after midnight, [travelSeconds] how long the trip takes.
     * Null when the place has no closing time, or you'd be there with more than 15 minutes to spare.
     */
    fun warning(status: String?, nowMinutes: Int, travelSeconds: Double): Warning? {
        val c = closing(status) ?: return null
        var close = c.second
        // "Closes 1 am" read at 10 in the evening is tomorrow's 1 am.
        if (close <= nowMinutes) close += 24 * 60
        val arrive = nowMinutes + travelSeconds / 60
        if (arrive >= close) return Warning(c.first, true)
        if (arrive > close - 15) return Warning(c.first, false)
        return null
    }
}
