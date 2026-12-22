package com.projectcitybuild.pcbridge.core.utils

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TrieTest {
    @Test
    fun `finds only complete words as exact matches`() {
        val trie = trieOf("testing", "test", "foo bar")

        assertTrue(trie.containsExact("test"))
        assertTrue(trie.containsExact("testing"))
        assertTrue(trie.containsExact("foo bar"))
        assertFalse(trie.containsExact("tes"))
        assertFalse(trie.containsExact("tests"))
        assertFalse(trie.containsExact("foobar"))
    }

    @Test
    fun `finds every word with the given prefix`() {
        val trie = trieOf("test", "testing", "tester", "foo")

        assertEquals(setOf("test", "testing", "tester"), trie.matchingPrefix("tes").toSet())
        assertEquals(setOf("test", "testing", "tester"), trie.matchingPrefix("test").toSet())
        assertEquals(listOf("testing"), trie.matchingPrefix("testi"))
        assertEquals(setOf("test", "testing", "tester", "foo"), trie.matchingPrefix("").toSet())
        assertEquals(emptyList<String>(), trie.matchingPrefix("bar"))
    }

    @Test
    fun `removes a word without affecting words that share its prefix`() {
        val trie = trieOf("test", "testing")

        trie.remove("test")

        assertFalse(trie.containsExact("test"))
        assertEquals(listOf("testing"), trie.matchingPrefix("te"))
    }

    private fun trieOf(vararg words: String) = Trie().apply { words.forEach(::insert) }
}
