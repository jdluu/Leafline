package com.jdluu.leafline.sync

import com.google.gson.JsonParser

object ReadingProgressMath {

    const val FULL_PERCENT = 100.0

    fun percentageFromLocator(locatorJson: String?): Double? {
        if (locatorJson.isNullOrBlank()) return null
        return try {
            val obj = JsonParser.parseString(locatorJson).asJsonObject
            val locations = obj.getAsJsonObject("locations") ?: return null
            val progression = locations.optionalProgression("totalProgression")
                ?: locations.optionalProgression("progression")
                ?: return null
            (progression.coerceIn(0.0, 1.0)) * FULL_PERCENT
        } catch (e: Exception) {
            null
        }
    }

    private fun com.google.gson.JsonObject.optionalProgression(name: String): Double? {
        val value = get(name) ?: return null
        if (!value.isJsonPrimitive) return null
        return runCatching { value.asJsonPrimitive.asDouble }.getOrNull()
    }

    fun roundedPercent(locatorJson: String?): Int? =
        percentageFromLocator(locatorJson)?.let { Math.round(it).toInt() }
}
