package app.mali.sms
import app.mali.money.Currency
import org.junit.Assert.*
import org.junit.Test
class ExtendedCurrencyParserTest {
 @Test fun explicitIsoCodesAcrossRegistry(){
  for(c in Currency.entries){
   val p=BankParser.parse("Purchase "+c.name+" 12 at DEMO. Balance "+c.name+" 88. Ref: DEMO123") as BankResult.Candidate
   assertEquals(c,p.amount.currency)
   assertEquals(app.mali.money.Money.parse("12",c),p.amount)
   assertEquals(app.mali.money.Money.parse("88",c),p.balance)
  }
 }
 @Test fun rejectsMixedCurrencyAndExcessPrecision(){
  assertTrue(BankParser.parse("Purchase EUR 12.00. Balance USD 88.00") is BankResult.Review)
  assertTrue(BankParser.parse("Purchase JPY 12.50") is BankResult.Review)
 }
 @Test fun legacyParserAlsoUnderstandsExplicitCodes(){
  val p=SmsParser(setOf("DEMO")).parse("DEMO","Purchase EUR 12.34 at DEMO") as ParseResult.Candidate
  assertEquals(Currency.EUR,p.money.currency);assertEquals(1234L,p.money.minor)
 }
}
