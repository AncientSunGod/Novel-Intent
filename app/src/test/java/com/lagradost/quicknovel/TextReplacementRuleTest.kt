package com.lagradost.quicknovel

import org.junit.Assert.assertEquals
import org.junit.Test

class TextReplacementRuleTest {
    @Test
    fun convertsLegacyLinkedHashMapValuesWithoutUnsafeCasts() {
        val legacy = listOf(
            linkedMapOf<String, Any>("find" to "foo", "replace" to "bar"),
            linkedMapOf<String, Any>("find" to "hello", "replace" to "world"),
        )

        assertEquals(
            listOf(
                TextReplacementRule("foo", "bar"),
                TextReplacementRule("hello", "world"),
            ),
            normalizeTextReplacementRules(legacy),
        )
    }

    @Test
    fun keepsAlreadyTypedRules() {
        val rules = listOf(TextReplacementRule("old", "new"))
        assertEquals(rules, normalizeTextReplacementRules(rules))
    }

    @Test
    fun ignoresMalformedOrBlankLegacyEntries() {
        val legacy = listOf(
            mapOf("find" to "valid", "replace" to "rule"),
            mapOf("find" to "   ", "replace" to "ignored"),
            mapOf("replace" to "missing find"),
            "not a rule",
        )

        assertEquals(
            listOf(TextReplacementRule("valid", "rule")),
            normalizeTextReplacementRules(legacy),
        )
    }

    @Test
    fun normalizesAndFiltersPerNovelAndGlobalScopes() {
        val bookA = buildBookReplacementKey("FreeWebNovel", "My Great Novel")
        val bookB = buildBookReplacementKey("WTR-LAB", "Another Story")
        val legacy = listOf(
            mapOf("find" to "globalOld", "replace" to "globalNew"),
            mapOf("find" to "heroA", "replace" to "Yu Liang", "scopeBookKey" to bookA!!),
            mapOf("find" to "heroB", "replace" to "Klein", "scopeBookKey" to bookB!!),
            mapOf("find" to "blankScope", "replace" to "ok", "scopeBookKey" to "   "),
        )

        val normalized = normalizeTextReplacementRules(legacy)
        assertEquals(4, normalized.size)
        assertEquals(null, normalized[0].scopeBookKey)
        assertEquals(bookA, normalized[1].scopeBookKey)
        assertEquals(bookB, normalized[2].scopeBookKey)
        assertEquals(null, normalized[3].scopeBookKey)

        val forBookA = filterTextReplacementsForBook(normalized, bookA)
        assertEquals(listOf("globalOld", "heroA", "blankScope"), forBookA.map { it.find })

        val forUnknown = filterTextReplacementsForBook(normalized, null)
        assertEquals(listOf("globalOld", "blankScope"), forUnknown.map { it.find })
    }
}

