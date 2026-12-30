package com.suppenterrine.murmel

/** Fügt die Texte der Abschnitte zusammen; leere (Stille) fallen weg. */
fun joinSegments(parts: List<String>): String =
    parts.map(String::trim).filter(String::isNotEmpty).joinToString(" ")

/** Setzt ein Leerzeichen davor, wenn der Cursor direkt an einem Wort steht. */
fun spacedAfter(before: CharSequence?, text: String): String {
    val last = before?.lastOrNull() ?: return text
    return if (last.isWhitespace() || last in "([{„\"'/") text else " $text"
}
