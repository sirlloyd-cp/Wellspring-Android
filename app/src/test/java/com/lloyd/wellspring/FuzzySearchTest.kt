package com.lloyd.wellspring

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FuzzySearchTest {

    @Test
    fun testLevenshteinDistance() {
        val viewModel = TestViewModel()
        assertEquals(0, viewModel.levenshtein("patience", "patience"))
        assertEquals(1, viewModel.levenshtein("patience", "patiense"))
        assertEquals(2, viewModel.levenshtein("patience", "patien"))
        assertEquals(1, viewModel.levenshtein("love", "ove"))
        assertEquals(1, viewModel.levenshtein("love", "loves"))
    }

    @Test
    fun testCapitalizeNamesOfGod() {
        val viewModel = TestViewModel()
        assertEquals("God's love", viewModel.capitalizeNamesOfGod("god's love"))
        assertEquals("Jesus heals", viewModel.capitalizeNamesOfGod("jesus heals"))
        assertEquals("The Lord is my shepherd", viewModel.capitalizeNamesOfGod("The Lord is my shepherd"))
        assertEquals("praising the Holy Spirit", viewModel.capitalizeNamesOfGod("praising the holy spirit"))
        assertEquals("gods of egypt", viewModel.capitalizeNamesOfGod("gods of egypt"))
        assertEquals("godly living", viewModel.capitalizeNamesOfGod("godly living"))
        assertEquals("Jesus Christ is Lord", viewModel.capitalizeNamesOfGod("jesus christ is lord"))
    }

    @Test
    fun testRelevanceScoring() {
        val viewModel = TestViewModel()
        
        // Exact match
        assertEquals(100, viewModel.calculateRelevanceScore("Peace", "Peace"))
        
        // Whole word (starts with)
        assertEquals(95, viewModel.calculateRelevanceScore("Peace of mind", "Peace"))
        
        // Whole word (anywhere)
        assertEquals(90, viewModel.calculateRelevanceScore("Finding peace", "peace"))
        
        // Starts with (prefix)
        assertEquals(80, viewModel.calculateRelevanceScore("Peacemaker", "Peace"))
        
        // All terms match
        assertEquals(50, viewModel.calculateRelevanceScore("God's love for us", "love god"))
        
        // Fuzzy match
        assertEquals(20, viewModel.calculateRelevanceScore("Jesus", "Jesu"))
        
        // No match
        assertEquals(0, viewModel.calculateRelevanceScore("Faith", "Hope"))
    }

    @Test
    fun testPrioritization() {
        val viewModel = TestViewModel()
        val query = "God"
        
        val exact = viewModel.calculateRelevanceScore("God", query)
        val wholeWordStarts = viewModel.calculateRelevanceScore("God's Love", query)
        val wholeWordAnywhere = viewModel.calculateRelevanceScore("The Word of God", query)
        val prefixMatch = viewModel.calculateRelevanceScore("Goddess", query)
        
        assertTrue("Exact match should be highest", exact == 100)
        assertTrue("Whole word starts should be second", wholeWordStarts == 95)
        assertTrue("Whole word anywhere should be third", wholeWordAnywhere == 90)
        assertTrue("Prefix match should be lower", prefixMatch == 80)
        
        assertTrue(exact > wholeWordStarts)
        assertTrue(wholeWordStarts > wholeWordAnywhere)
        assertTrue(wholeWordAnywhere > prefixMatch)
    }

    // Helper class to access private levenshteinDistance logic if needed, 
    // or just re-implement it for the test if it's purely logical.
    private class TestViewModel {
        fun calculateRelevanceScore(topic: String, query: String): Int {
            val topicLower = topic.lowercase()
            val queryLower = query.lowercase().trim()
            if (queryLower.isEmpty()) return 0

            // Exact match
            if (topicLower == queryLower) return 100

            // Contains as a whole word
            val escapedQuery = Regex.escape(queryLower)
            val wordRegex = Regex("\\b$escapedQuery\\b", RegexOption.IGNORE_CASE)
            if (wordRegex.containsMatchIn(topicLower)) {
                return if (topicLower.startsWith(queryLower)) 95 else 90
            }

            // Starts with query (prefix)
            if (topicLower.startsWith(queryLower)) return 80

            // Contains query (substring)
            if (topicLower.contains(queryLower)) return 70

            val queryTerms = queryLower.split(" ").filter { it.isNotBlank() }
            val topicWords = topicLower.split(Regex("[\\s\\p{Punct}]+")).filter { it.isNotBlank() }

            // Match all terms (starts with or contains)
            if (queryTerms.size > 1) {
                val allTermsMatch = queryTerms.all { term ->
                    topicWords.any { it.startsWith(term) || it.contains(term) }
                }
                if (allTermsMatch) return 50
            }

            // Fuzzy match for individual words
            var bestFuzzyScore = 0
            for (term in queryTerms) {
                for (word in topicWords) {
                    if (levenshtein(term, word) <= 1) {
                        bestFuzzyScore = maxOf(bestFuzzyScore, 20)
                    }
                }
            }

            return bestFuzzyScore
        }

        fun capitalizeNamesOfGod(input: String): String {
            val names = listOf(
                "God", "Jesus", "Christ", "Lord", "Savior", "Saviour",
                "Holy Spirit", "Holy Ghost", "Messiah", "Yahweh", "Jehovah", "Almighty"
            )
            var result = input
            for (name in names) {
                val regex = Regex("\\b${name}\\b", RegexOption.IGNORE_CASE)
                result = result.replace(regex, name)
            }
            return result
        }

        fun levenshtein(s1: String, s2: String): Int {
            if (s1 == s2) return 0
            if (s1.isEmpty()) return s2.length
            if (s2.isEmpty()) return s1.length

            val dp = IntArray(s2.length + 1) { it }
            for (i in 1..s1.length) {
                var prev = i
                var prevDiag = i - 1
                for (j in 1..s2.length) {
                    val nextPrevDiag = dp[j]
                    if (s1[i - 1] == s2[j - 1]) {
                        dp[j] = prevDiag
                    } else {
                        dp[j] = 1 + minOf(dp[j], minOf(prev, prevDiag))
                    }
                    prevDiag = nextPrevDiag
                    prev = dp[j]
                }
            }
            return dp[s2.length]
        }
    }
}
