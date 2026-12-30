package com.suppenterrine.murmel

/** Fügt die Texte der Abschnitte zusammen; leere (Stille) fallen weg. */
fun joinSegments(parts: List<String>): String =
    parts.map(String::trim).filter(String::isNotEmpty).joinToString(" ")

/** Setzt ein Leerzeichen davor, wenn der Cursor direkt an einem Wort steht. */
fun spacedAfter(before: CharSequence?, text: String): String {
    val last = before?.lastOrNull() ?: return text
    return if (last.isWhitespace() || last in "([{„\"'/") text else " $text"
}

/** Nemotron hängt die erkannte Sprache als Marke an, etwa `<de-DE>`. */
fun withoutLanguageTag(text: String): String =
    text.replace(LANGUAGE_TAG, " ").replace(DOUBLE_SPACE, " ").trim()

private val LANGUAGE_TAG = Regex("""\s*<[a-z]{2,3}(-[A-Za-z]{2,4})?>\s*""")
private val DOUBLE_SPACE = Regex(" {2,}")

/**
 * Führt Buch, was beim Mitschreiben schon im Feld steht, und sagt, was als
 * Nächstes zu löschen und einzufügen ist.
 */
class LiveText {
    data class Edit(val delete: Int, val insert: String)

    var written = ""
        private set

    /** Zwischenstand: nur anhängen, nie korrigieren. Sonst zappelt der Text. */
    fun advance(text: String): Edit {
        if (!text.startsWith(written)) return Edit(0, "")
        return Edit(0, text.substring(written.length)).also { written = text }
    }

    /** Endstand: weicht er ab, wird ab der ersten Abweichung ersetzt. */
    fun finish(text: String): Edit {
        val same = written.commonPrefixWith(text).length
        return Edit(written.length - same, text.substring(same)).also { written = text }
    }
}
