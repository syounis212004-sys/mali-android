package app.mali.money
import org.junit.Test
import org.junit.Assert.*
class CurrencyRegistryTest {
 @Test fun selectedRegistryAndIsoPrecision(){
  val codes="ILS USD JOD EUR EGP SAR AED KWD QAR BHD OMR IQD LBP SYP YER LYD TND DZD MAD SDG GBP TRY PKR CNY INR CAD AUD CHF JPY SEK NOK RUB".split(" ").toSet()
  assertEquals(codes,Currency.values().map{it.name}.toSet())
  Currency.values().forEach{c->assertEquals(c.name,java.util.Currency.getInstance(c.name).defaultFractionDigits,c.scale)}
 }
 @Test fun exactNewCurrencyScales(){
  assertEquals(1234L,Money.parse("1.234",Currency.valueOf("KWD")).minor)
  assertEquals(123L,Money.parse("123",Currency.valueOf("JPY")).minor)
  assertTrue(runCatching{Money.parse("1.1",Currency.valueOf("JPY"))}.exceptionOrNull() is ArithmeticException)
 }
 @Test fun unknownCurrencyRejected(){
  assertTrue(runCatching{Currency.valueOf("XXX")}.exceptionOrNull() is IllegalArgumentException)
 }
}
