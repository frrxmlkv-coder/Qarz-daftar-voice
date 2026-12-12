package uz.qarzdaftar.pro

import org.junit.Assert.assertEquals
import org.junit.Test
import uz.qarzdaftar.pro.core.Calc
import java.math.BigDecimal

class CalcTest {

    private fun check(expr: String, expected: String) =
        assertEquals(expr, 0, Calc.eval(expr).compareTo(BigDecimal(expected)))

    @Test fun basics() {
        check("2+3×4", "14")
        check("(2+3)×4", "20")
        check("100÷8", "12.5")
        check("1250000−250000", "1000000")
        check("−5+10", "5")
        check("1,5×2", "3")
    }

    @Test fun percent() {
        check("200000+10%", "220000")
        check("200000−25%", "150000")
        check("50%", "0.5")
        check("1000×10%", "100")
    }

    @Test fun format() {
        assertEquals("1 250 000", Calc.format(BigDecimal("1250000")))
        assertEquals("12,5", Calc.format(BigDecimal("12.5")))
        assertEquals("−3 000", Calc.format(BigDecimal("-3000")))
        assertEquals("0,33", Calc.format(BigDecimal("0.3333")))
    }

    @Test(expected = Calc.CalcError::class)
    fun divideByZero() { Calc.eval("5÷0") }
}
