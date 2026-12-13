package com.lloyd.wellspring.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class ApiBible(
    val id: String,
    val name: String,
    val abbreviation: String,
    val language: String
)

class ApiBibleClient(private val statsManager: StatsManager? = null) {
    suspend fun getBibles(): List<ApiBible> = withContext(Dispatchers.IO) {
        val response = try {
            getJson("$BASE_URL/bibles")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            return@withContext emptyList()
        }
        val data = response.optJSONArray("data") ?: return@withContext emptyList()
        buildList {
            for (index in 0 until data.length()) {
                val item = data.optJSONObject(index) ?: continue
                val language = item.optJSONObject("language")?.optString("name").orEmpty()
                add(
                    ApiBible(
                        id = item.optString("id"),
                        name = item.optString("name"),
                        abbreviation = item.optString("abbreviation"),
                        language = language
                    )
                )
            }
        }
    }

    suspend fun searchBibles(query: String): List<ApiBible> {
        val bibles = getBibles().sortedWith(
            compareBy<ApiBible> { it.language }.thenBy { it.name }
        )
        val normalizedQuery = query.trim()

        return if (normalizedQuery.isEmpty()) {
            bibles
        } else {
            bibles.filter { bible ->
                bible.name.contains(normalizedQuery, ignoreCase = true) ||
                    bible.abbreviation.contains(normalizedQuery, ignoreCase = true) ||
                    bible.language.contains(normalizedQuery, ignoreCase = true)
            }
        }
    }

    suspend fun getVerseText(bibleId: String, reference: String): String? = withContext(Dispatchers.IO) {
        reference.toApiBiblePassageId()?.let { passageId ->
            getPassageText(bibleId, passageId)?.let { return@withContext it }
        }

        val search = getJson(
            "$BASE_URL/bibles/${bibleId.encodeUrl()}/search" +
                "?query=${reference.encodeUrl()}&limit=1&sort=relevance"
        )
        val data = search.optJSONObject("data") ?: return@withContext null
        val verseId = data.optJSONArray("verses")
            ?.optJSONObject(0)
            ?.optString("id")
            ?.takeIf { it.isNotBlank() }
            ?: data.optJSONArray("passages")
                ?.optJSONObject(0)
                ?.optString("id")
                ?.takeIf { it.isNotBlank() }
            ?: return@withContext null

        getPassageText(bibleId, verseId)
    }

    internal fun chapterSelection(reference: String): ChapterSelection? {
        val passageId = reference.toApiBiblePassageId() ?: return null
        val first = passageId.substringBefore('-').split('.')
        val last = passageId.substringAfter('-', passageId).split('.')
        if (first[0] != last[0]) return null
        val firstChapter = first[1].toIntOrNull() ?: return null
        val lastChapter = last[1].toIntOrNull() ?: return null
        val firstVerse = first[2].toIntOrNull() ?: return null
        val lastVerse = last[2].toIntOrNull() ?: return null
        if (firstChapter > lastChapter || (firstChapter == lastChapter && firstVerse > lastVerse)) {
            return null
        }
        return ChapterSelection(first[0], firstChapter, lastChapter, firstVerse, lastVerse)
    }

    internal suspend fun getChapter(
        translation: BibleTranslation,
        bookId: String,
        chapter: Int
    ): BibleChapter? = withContext(Dispatchers.IO) {
        val bibleId = translation.apiBibleId
        if (bibleId != null) {
            getApiBibleChapter(bibleId, bookId, chapter)
        } else {
            val edition = when (translation.localVersion) {
                BibleVersion.WEB -> "web"
                BibleVersion.ASV -> "asv"
                null -> return@withContext null
            }
            getPublicChapter(edition, bookId, chapter)
        }
    }

    private fun getPublicChapter(edition: String, bookId: String, chapter: Int): BibleChapter? {
        val entries = getJson("https://bible-api.com/data/$edition/$bookId/$chapter")
            .optJSONArray("verses") ?: return null
        val verses = buildList {
            for (index in 0 until entries.length()) {
                val verse = entries.getJSONObject(index)
                add(ChapterVerse(verse.getString("verse"), verse.getString("text").trim()))
            }
        }
        if (verses.isEmpty()) return null
        return BibleChapter("${entries.getJSONObject(0).getString("book")} $chapter", verses)
    }

    private fun getApiBibleChapter(bibleId: String, bookId: String, chapter: Int): BibleChapter? {
        val data = getJson(
            "$BASE_URL/bibles/${bibleId.encodeUrl()}/chapters/$bookId.$chapter" +
                "?content-type=text&include-notes=false&include-titles=false" +
                "&include-chapter-numbers=false&include-verse-numbers=true"
        ).optJSONObject("data") ?: return null
        val content = data.getString("content")
        val markers = chapterVerseMarker.findAll(content).toList()
        val verses = buildList {
            val opening = content.substring(0, markers.firstOrNull()?.range?.first ?: content.length)
                .cleanVerseText()
            if (opening.isNotBlank()) add(ChapterVerse("", opening))
            markers.forEachIndexed { index, marker ->
                val end = markers.getOrNull(index + 1)?.range?.first ?: content.length
                val text = content.substring(marker.range.last + 1, end).cleanVerseText()
                if (text.isNotBlank()) add(ChapterVerse(marker.groupValues[1], text))
            }
        }
        if (verses.isEmpty()) return null
        return BibleChapter(data.optString("reference", "$bookId $chapter"), verses, data.optString("copyright"))
    }

    private fun getPassageText(bibleId: String, passageId: String): String? {
        val passage = getJson(
            "$BASE_URL/bibles/${bibleId.encodeUrl()}/passages/${passageId.encodeUrl()}" +
                "?content-type=text" +
                "&include-notes=false" +
                "&include-titles=false" +
                "&include-chapter-numbers=false" +
                "&include-verse-numbers=false" +
                "&include-verse-spans=false"
        )
        return passage.optJSONObject("data")
            ?.optString("content")
            ?.cleanVerseText()
            ?.takeIf { it.isNotBlank() }
    }

    private fun getJson(url: String): JSONObject {
        statsManager?.incrementApiCalls()
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            if (url.startsWith("$BASE_URL/")) setRequestProperty("api-key", API_KEY)
            setRequestProperty("Accept", "application/json")
        }

        return try {
            val code = connection.responseCode
            check(code in 200..299) { "Bible request failed with HTTP $code" }
            connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
        } finally {
            connection.disconnect()
        }
    }

    private fun String.encodeUrl(): String =
        URLEncoder.encode(this, StandardCharsets.UTF_8.name())

    private fun String.cleanVerseText(): String =
        replace(Regex("\\s+"), " ")
            .replace("¶", "")
            .trim()

    private fun String.toApiBiblePassageId(): String? {
        val parts = split("-", limit = 2)
        val start = parts.firstOrNull()?.toApiBibleVerseId() ?: return null
        if (parts.size == 1) return start

        val end = parts[1].toApiBibleVerseId() ?: parts[1].toApiBibleVerseId(start)
        return if (end != null) "$start-$end" else null
    }

    private fun String.toApiBibleVerseId(previousVerseId: String? = null): String? {
        val value = trim()
        if (value.isEmpty()) return null

        val pieces = value.split(".")
        if (pieces.size >= 3) {
            val verse = pieces.last().takeIf { it.all(Char::isDigit) } ?: return null
            val chapter = pieces[pieces.lastIndex - 1].takeIf { it.all(Char::isDigit) } ?: return null
            val book = pieces.dropLast(2).joinToString(".")
            val bookId = book.toApiBibleBookId() ?: return null
            return "$bookId.$chapter.$verse"
        }

        if (pieces.size == 2 && previousVerseId != null) {
            val verse = pieces.last().takeIf { it.all(Char::isDigit) } ?: return null
            val chapter = pieces.first().takeIf { it.all(Char::isDigit) } ?: return null
            val bookId = previousVerseId.substringBefore(".")
            return "$bookId.$chapter.$verse"
        }

        if (pieces.size == 1 && previousVerseId != null && value.all(Char::isDigit)) {
            val bookAndChapter = previousVerseId.substringBeforeLast(".")
            return "$bookAndChapter.$value"
        }

        return null
    }

    private fun String.toApiBibleBookId(): String? {
        val key = trim()
            .lowercase()
            .replace(".", " ")
            .replace(Regex("\\s+"), " ")
        return bookIds[key]
    }

    companion object {
        private val API_KEY = com.lloyd.wellspring.BuildConfig.API_BIBLE_KEY
        private const val BASE_URL = "https://api.scripture.api.bible/v1"

        private val chapterVerseMarker = Regex("""\[(\d+[a-z]?(?:-\d+[a-z]?)?)]""")

        private val bookIds = mapOf(
            "genesis" to "GEN",
            "gen" to "GEN",
            "exodus" to "EXO",
            "exod" to "EXO",
            "leviticus" to "LEV",
            "lev" to "LEV",
            "numbers" to "NUM",
            "num" to "NUM",
            "deuteronomy" to "DEU",
            "deut" to "DEU",
            "joshua" to "JOS",
            "josh" to "JOS",
            "judges" to "JDG",
            "judg" to "JDG",
            "ruth" to "RUT",
            "1 samuel" to "1SA",
            "1sam" to "1SA",
            "2 samuel" to "2SA",
            "2sam" to "2SA",
            "1 kings" to "1KI",
            "1kgs" to "1KI",
            "2 kings" to "2KI",
            "2kgs" to "2KI",
            "1 chronicles" to "1CH",
            "1chr" to "1CH",
            "2 chronicles" to "2CH",
            "2chr" to "2CH",
            "ezra" to "EZR",
            "nehemiah" to "NEH",
            "neh" to "NEH",
            "esther" to "EST",
            "esth" to "EST",
            "job" to "JOB",
            "psalms" to "PSA",
            "psalm" to "PSA",
            "ps" to "PSA",
            "proverbs" to "PRO",
            "prov" to "PRO",
            "ecclesiastes" to "ECC",
            "eccl" to "ECC",
            "song of solomon" to "SNG",
            "song of songs" to "SNG",
            "song" to "SNG",
            "isaiah" to "ISA",
            "isa" to "ISA",
            "jeremiah" to "JER",
            "jer" to "JER",
            "lamentations" to "LAM",
            "lam" to "LAM",
            "ezekiel" to "EZK",
            "ezek" to "EZK",
            "daniel" to "DAN",
            "dan" to "DAN",
            "hosea" to "HOS",
            "hos" to "HOS",
            "joel" to "JOL",
            "amos" to "AMO",
            "obadiah" to "OBA",
            "obad" to "OBA",
            "jonah" to "JON",
            "micah" to "MIC",
            "mic" to "MIC",
            "nahum" to "NAM",
            "nah" to "NAM",
            "habakkuk" to "HAB",
            "hab" to "HAB",
            "zephaniah" to "ZEP",
            "zeph" to "ZEP",
            "haggai" to "HAG",
            "hag" to "HAG",
            "zechariah" to "ZEC",
            "zech" to "ZEC",
            "malachi" to "MAL",
            "mal" to "MAL",
            "matthew" to "MAT",
            "matt" to "MAT",
            "mark" to "MRK",
            "luke" to "LUK",
            "john" to "JHN",
            "acts" to "ACT",
            "romans" to "ROM",
            "rom" to "ROM",
            "1 corinthians" to "1CO",
            "1cor" to "1CO",
            "2 corinthians" to "2CO",
            "2cor" to "2CO",
            "galatians" to "GAL",
            "gal" to "GAL",
            "ephesians" to "EPH",
            "eph" to "EPH",
            "philippians" to "PHP",
            "phil" to "PHP",
            "colossians" to "COL",
            "col" to "COL",
            "1 thessalonians" to "1TH",
            "1thess" to "1TH",
            "2 thessalonians" to "2TH",
            "2thess" to "2TH",
            "1 timothy" to "1TI",
            "1tim" to "1TI",
            "2 timothy" to "2TI",
            "2tim" to "2TI",
            "titus" to "TIT",
            "philemon" to "PHM",
            "phlm" to "PHM",
            "hebrews" to "HEB",
            "heb" to "HEB",
            "james" to "JAS",
            "jas" to "JAS",
            "1 peter" to "1PE",
            "1pet" to "1PE",
            "2 peter" to "2PE",
            "2pet" to "2PE",
            "1 john" to "1JN",
            "1john" to "1JN",
            "2 john" to "2JN",
            "2john" to "2JN",
            "3 john" to "3JN",
            "3john" to "3JN",
            "jude" to "JUD",
            "revelation" to "REV",
            "rev" to "REV"
        )
    }
}
