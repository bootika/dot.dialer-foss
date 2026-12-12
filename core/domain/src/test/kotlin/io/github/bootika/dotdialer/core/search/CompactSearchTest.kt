package io.github.bootika.dotdialer.core.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.util.concurrent.CancellationException

class CompactSearchTest {
    @Test fun t9MatchesTheOriginalWordPrefixes() {
        for (text in listOf("Ștefan-Țicu", "École 234", "ß Ægir", "A😀b", "Îți", "李 123", "İstanbul", "9/000")) {
            for (fold in listOf(true, false)) {
                val words = SearchTextNormalizer.toT9(text, fold).split(' ')
                val normalized = SearchTextNormalizer.normalize(text, fold)
                for (query in words.filter(String::isNotEmpty).flatMap { word ->
                    (1..word.length).map(word::take) + listOf(word + "1", "99", "123", "0")
                }) {
                    assertEquals(words.any { it.startsWith(query) }, SearchTextNormalizer.matchesT9(normalized, query))
                }
            }
        }
    }

    @Test fun cancellationInterruptsIndexConstruction() {
        var count = 0
        val documents = List(1000) { SearchDocument("$it", SearchDocumentKind.CONTACT, it, "Ștefan $it") }
        assertThrows(CancellationException::class.java) {
            LocalSearchIndex.build(documents) { if (++count == 10) throw CancellationException() }
        }
        assertEquals(10, count)
    }

    @Test fun longSecondaryValuesRemainSearchableIncludingTheirEnd() {
        val notes = "abc ".repeat(10000) + "Școală"
        val index = LocalSearchIndex.build(listOf(SearchDocument("1", SearchDocumentKind.CONTACT, 1, "A", listOf(notes))))
        assertEquals(1, index.search("scoala").size)
        assertEquals(0, index.search("scoala", SearchOptions(foldDiacritics = false)).size)
        assertEquals(1, index.search("726252", SearchOptions(includeT9 = true)).size)
    }
}
