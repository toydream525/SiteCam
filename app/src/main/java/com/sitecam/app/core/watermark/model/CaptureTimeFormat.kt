package com.sitecam.app.core.watermark.model

import org.json.JSONObject

object CaptureTimeFormat {
    fun mask(json: JSONObject): Int = if (json.has("timeMask")) json.optInt("timeMask", 15) and 15
        else if (json.optBoolean("dateOnly")) 3 else 15

    private val standard = Regex("""(\d{4})[.\-/](\d{2})[.\-/](\d{2})[ T](\d{2}):(\d{2}):(\d{2})""")
    fun override(text: String, mask: Int): String {
        if (mask == 0) return ""
        if (mask == 15) return text
        val match = standard.matchEntire(text) ?: return text
        val (year, month, day, hour, minute, second) = match.destructured
        return format(mask, year, month, day, hour, minute, second)
    }

    fun format(mask: Int, year: String, month: String, day: String, hour: String, minute: String, second: String): String {
        val date = listOfNotNull(year.takeIf { mask and 1 != 0 },
            "$month.$day".takeIf { mask and 2 != 0 }).joinToString(".")
        val time = when {
            mask and 4 != 0 && mask and 8 != 0 -> "$hour:$minute:$second"
            mask and 4 != 0 -> "$hour:$minute"
            mask and 8 != 0 -> "${second}秒"
            else -> ""
        }
        return listOf(date, time).filter { it.isNotEmpty() }.joinToString(" ")
    }
}
