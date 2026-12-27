package id.bar.island

import org.junit.Assert.*
import org.junit.Test

class TranslationChunksTest {
    @Test fun textBeyondTheFirstChunkIsKept() {
        val text = "a".repeat(3000) + ". " + "b".repeat(9000)
        val parts = Translator.chunks(text)
        assertEquals(3001, parts.first().length)
        assertTrue(parts.all { it.length <= 5000 })
        assertEquals(text, parts.joinToString(""))
    }

    @Test fun preservesSurrogatePairAtBoundary() {
        val text = "x".repeat(4999) + "\uD83D\uDE00" + "y"
        val parts = Translator.chunks(text)
        assertEquals(4999, parts.first().length)
        assertEquals(text, parts.joinToString(""))
    }
}
