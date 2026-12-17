package com.jdluu.leafline.library.data.local

import androidx.room.TypeConverter
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken

class Converters {
    @TypeConverter
    fun fromAuthors(authors: List<String>): String {
        return gson.toJson(authors)
    }

    @TypeConverter
    fun toAuthors(authorsJson: String): List<String> {
        if (authorsJson.isEmpty()) return emptyList()
        val type = object : TypeToken<List<String>>() {}.type
        // Rows written before HTML escaping was turned off hold `'` for an
        // apostrophe; Gson decodes that form and the plain one alike.
        return gson.fromJson(authorsJson, type)
    }

    companion object {
        internal val gson: Gson = GsonBuilder().disableHtmlEscaping().create()
    }
}
