package com.lloyd.wellspring.data

internal data class ChapterSelection(
    val bookId: String,
    val firstChapter: Int,
    val lastChapter: Int,
    val firstVerse: Int,
    val lastVerse: Int
) {
    fun selectedVerses(chapter: Int): IntRange {
        val start = if (chapter == firstChapter) firstVerse else 1
        val end = if (chapter == lastChapter) lastVerse else Int.MAX_VALUE
        return start..end
    }
}

internal data class BibleChapter(
    val reference: String,
    val verses: List<ChapterVerse>,
    val copyright: String = ""
)

internal data class ChapterVerse(val number: String, val text: String) {
    fun overlaps(selection: IntRange): Boolean {
        val first = number.takeWhile(Char::isDigit).toIntOrNull() ?: return false
        val last = number.substringAfter('-', "")
            .takeWhile(Char::isDigit).toIntOrNull() ?: first
        return first <= selection.last && last >= selection.first
    }
}
