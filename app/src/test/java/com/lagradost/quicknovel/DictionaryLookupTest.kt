package com.lagradost.quicknovel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DictionaryLookupTest {

    @Test
    fun normalizeAndCandidateWordsHandlePunctuationAndInflections() {
        assertEquals("ephemeral", DictionaryLookupParser.normalizeLookupWord("“Ephemeral,”"))
        assertEquals("king", DictionaryLookupParser.normalizeLookupWord("king’s"))
        assertEquals("shadow", DictionaryLookupParser.normalizeLookupWord("shadow — swiftly"))
        assertEquals("", DictionaryLookupParser.normalizeLookupWord("..."))

        val running = DictionaryLookupParser.candidateLookupWords("running")
        assertTrue(running.contains("running"))
        assertTrue(running.contains("run"))

        val stories = DictionaryLookupParser.candidateLookupWords("stories")
        assertTrue(stories.contains("story"))

        val walked = DictionaryLookupParser.candidateLookupWords("walked")
        assertTrue(walked.contains("walk"))
    }

    @Test
    fun parseDictionaryResponseExtractsPhoneticMeaningsExamplesAndSynonyms() {
        val sampleJson = """
            [
              {
                "word": "ephemeral",
                "phonetics": [{"text": "/ɪˈfɛm.ə.ɹəl/"}],
                "meanings": [
                  {
                    "partOfSpeech": "adjective",
                    "definitions": [
                      {
                        "definition": "Lasting for a very short time.",
                        "example": "Fashions are ephemeral, changing with every season.",
                        "synonyms": ["fleeting", "brief", "ephemeral"],
                        "antonyms": ["permanent"]
                      }
                    ],
                    "synonyms": ["transient", "short-lived"],
                    "antonyms": ["enduring"]
                  },
                  {
                    "partOfSpeech": "noun",
                    "definitions": [
                      {
                        "definition": "Something that lasts for a short time."
                      }
                    ]
                  }
                ]
              }
            ]
        """.trimIndent()

        val entry = DictionaryLookupParser.parseDictionaryResponse(sampleJson, "ephemeral")
        assertNotNull(entry)
        assertEquals("ephemeral", entry!!.word)
        assertEquals("/ɪˈfɛm.ə.ɹəl/", entry.phonetic)
        assertEquals(2, entry.meanings.size)

        val adj = entry.meanings[0]
        assertEquals("adjective", adj.partOfSpeech)
        assertEquals("Lasting for a very short time.", adj.definitions[0].definition)
        assertEquals("Fashions are ephemeral, changing with every season.", adj.definitions[0].example)
        assertTrue(adj.synonyms.contains("transient"))
        assertTrue(adj.synonyms.contains("fleeting"))
        assertTrue(!adj.synonyms.contains("ephemeral"))
        assertTrue(adj.antonyms.contains("enduring"))
        assertTrue(adj.antonyms.contains("permanent"))
    }

    @Test
    fun parseDictionaryResponseHandlesInvalidOrEmptyJson() {
        assertNull(DictionaryLookupParser.parseDictionaryResponse("", "word"))
        assertNull(DictionaryLookupParser.parseDictionaryResponse("{\"title\":\"No Definitions Found\"}", "zzzz"))
        assertNull(DictionaryLookupParser.parseDictionaryResponse("[]", "zzzz"))
    }
}
