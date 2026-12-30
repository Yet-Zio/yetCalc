package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import yetzio.yetcalc.floating.KeypadInput

class KeypadInputTest {
    private fun typed(keys: String) = KeypadInput().apply { for (key in keys) if (key == 'b') typeBracket() else type(key.toString()) }

    @Test
    fun oneKeyOpensAndClosesBrackets() {
        assertEquals("(1+2)*(3)", typed("b1+2b*b3b").text)
        assertEquals("((1+2)*3)", typed("bb1+2b*3b").text)
        assertEquals("(5%)", typed("b5%b").text)
        // Nothing to close
        assertEquals("5(", typed("5b").text)
    }

    @Test
    fun numbersStartAgainAfterAResult() {
        val input = typed("1+2")
        input.showResult("3")
        assertFalse(input.canCalculate())
        input.type("+")
        assertEquals("3+", input.text)

        input.showResult("3")
        input.type("7")
        assertEquals("7", input.text)

        input.showResult("3")
        input.typeBracket()
        assertEquals("(", input.text)
    }

    @Test
    fun deletes() {
        val input = typed("12")
        input.delete()
        assertEquals("1", input.text)
        assertTrue(input.canCalculate())
        input.delete()
        input.delete()
        assertEquals("", input.text)
        assertFalse(input.canCalculate())
    }
}
