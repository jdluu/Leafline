package com.jdluu.leafline.hardcover

object HardcoverIsbn {

    private val ISBN13 = Regex("^[0-9]{13}$")
    private val ISBN10 = Regex("^[0-9]{9}[0-9X]$")

    fun isbn13From(identifier: String?): String? {
        val raw = identifier?.trim().orEmpty()
        if (raw.isEmpty()) return null

        val body = stripScheme(raw)
        val compact = body.replace("-", "").replace(" ", "").uppercase()
        return when {
            ISBN13.matches(compact) -> compact.takeIf(::isValidIsbn13)
            ISBN10.matches(compact) -> isbn10To13(compact)
            else -> null
        }
    }

    private fun stripScheme(raw: String): String {
        val lower = raw.lowercase()
        val cut = when {
            lower.startsWith("urn:isbn") -> "urn:isbn".length
            lower.startsWith("isbn") -> "isbn".length
            else -> return raw.trim()
        }
        return raw.substring(cut).trim().trimStart(':', ' ').trim()
    }

    private fun isbn10To13(isbn10: String): String? {
        if (!isValidIsbn10(isbn10)) return null
        val core = "978" + isbn10.take(9)
        return core + checkDigit13(core)
    }

    private fun isValidIsbn10(isbn10: String): Boolean {
        var sum = 0
        for (index in 0 until 10) {
            val char = isbn10[index]
            val value = if (char == 'X') 10 else char.digitToIntOrNull() ?: return false
            sum += (10 - index) * value
        }
        return sum % 11 == 0
    }

    private fun isValidIsbn13(isbn13: String): Boolean {
        var sum = 0
        for (index in 0 until 13) {
            val value = isbn13[index].digitToIntOrNull() ?: return false
            sum += value * if (index % 2 == 0) 1 else 3
        }
        return sum % 10 == 0
    }

    private fun checkDigit13(twelveDigits: String): String {
        var sum = 0
        for (index in 0 until 12) {
            val value = twelveDigits[index].digitToIntOrNull() ?: return ""
            sum += value * if (index % 2 == 0) 1 else 3
        }
        return ((10 - sum % 10) % 10).toString()
    }
}
