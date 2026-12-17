package com.jdluu.leafline.library.data

import com.google.gson.JsonParser

object LocatorIdentity {

    fun key(locatorJson: String): String {
        return try {
            val obj = JsonParser.parseString(locatorJson).asJsonObject
            val href = obj.get("href")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
            val locations = obj.get("locations")?.takeIf { it.isJsonObject }?.toString().orEmpty()
            "$href|$locations"
        } catch (e: Exception) {
            locatorJson
        }
    }

    fun displayTitle(locatorJson: String): String? {
        return try {
            val obj = JsonParser.parseString(locatorJson).asJsonObject
            obj.get("title")?.takeIf { it.isJsonPrimitive }?.asString
                ?: obj.get("href")?.takeIf { it.isJsonPrimitive }?.asString
                    ?.substringAfterLast('/')?.substringBefore('#')
        } catch (e: Exception) {
            null
        }
    }
}
