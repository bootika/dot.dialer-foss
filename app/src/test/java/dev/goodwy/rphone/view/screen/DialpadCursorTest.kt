package dev.goodwy.rphone.view.screen

import org.junit.Assert.assertEquals
import org.junit.Test

class DialpadCursorTest {
    @Test
    fun editsMatch437AcrossCursorPositions() {
        for (number in listOf("", "0", "+40123", "*123#", "1,23;4")) {
            for (position in -2..number.length + 2) {
                val at = position.coerceIn(0, number.length)
                for (text in listOf("", "0", "+", "*#", "12,34;5")) {
                    var writes = 0
                    insertDialpadText(number, position, text) { result, cursor ->
                        writes++
                        assertEquals(number.take(at) + text + number.drop(at), result)
                        assertEquals(at + text.length, cursor)
                    }
                    assertEquals(1, writes)
                }
                var writes = 0
                eraseDialpadDigit(number, position) { result, cursor ->
                    writes++
                    assertEquals(number.take(at - 1) + number.drop(at), result)
                    assertEquals(at - 1, cursor)
                }
                // A stale negative cursor must not trigger even a normalization write.
                assertEquals(if (at > 0) 1 else 0, writes)
            }
        }
    }
}
