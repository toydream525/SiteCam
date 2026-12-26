package com.sitecam.app.core.watermark.model

import org.json.JSONObject

data class WatermarkPresentation(val titles: Map<String,String> = emptyMap(), val timeMask: Int = 15) {
    fun toggleTimePart(bit: Int): WatermarkPresentation = copy(timeMask = timeMask xor bit)
    fun encode(): String = JSONObject().put("titles", JSONObject(titles)).put("timeMask", timeMask).toString()
    companion object {
        fun decode(raw: String?): WatermarkPresentation = runCatching {
            val json = JSONObject(raw ?: "{}")
            val titles = json.optJSONObject("titles")
            WatermarkPresentation(titles?.keys()?.asSequence()?.associateWith { titles.optString(it) } ?: emptyMap(), CaptureTimeFormat.mask(json))
        }.getOrDefault(WatermarkPresentation())
    }
}
