package app.mali
import app.mali.money.*
import org.junit.Test
import org.junit.Assert.*
class QuickAmountTest{
 @Test fun exactArithmeticAndPrecedence(){
  assertEquals(1400L,QuickAmount.evaluate("١٠+٢×٢",Currency.ILS).minor)
  assertEquals(500L,QuickAmount.evaluate("10÷2",Currency.ILS).minor)
  assertTrue(runCatching{QuickAmount.evaluate("10÷3",Currency.ILS)}.isFailure)
  assertTrue(runCatching{QuickAmount.evaluate("10-20",Currency.ILS)}.isFailure)
 }
}
