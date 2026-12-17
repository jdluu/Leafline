package com.jdluu.leafline.library

enum class ReadingStatus(val dbValue: String) {
    UNREAD("unread"),
    READING("reading"),
    FINISHED("finished");

    val whenOpened: ReadingStatus
        get() = if (this == UNREAD) READING else this

    companion object {
        fun fromDb(value: String?): ReadingStatus {
            return entries.firstOrNull { it.dbValue == value } ?: UNREAD
        }
    }
}
