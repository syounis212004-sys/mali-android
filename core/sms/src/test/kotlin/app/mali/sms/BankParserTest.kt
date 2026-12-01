package app.mali.sms
import app.mali.money.Currency
import org.junit.Test
import org.junit.Assert.*
class BankParserTest{
 @Test fun separatesAmountBalanceAndReference(){
  val p=BankParser.parse("تم خصم ٨٥٫٥٠ شيكل لدى متجر تجريبي. الرصيد المتاح ٢٤٥٠٫٥٠ شيكل. Ref: ABC123") as BankResult.Candidate
  assertEquals(8550L,p.amount.minor);assertEquals(245050L,p.balance!!.minor);assertEquals("ABC123",p.reference);assertFalse(p.income)
 }
 @Test fun creditEnglish(){val p=BankParser.parse("Your account ending 1234 has been credited with USD 250.00. Available balance USD 1250.00.") as BankResult.Candidate;assertTrue(p.income);assertEquals(25000L,p.amount.minor);assertEquals("1234",p.suffix)}
 @Test fun hebrewDebit(){val p=BankParser.parse("בוצע חיוב בסך 120.00 ₪ בבית העסק DEMO.") as BankResult.Candidate;assertEquals(12000L,p.amount.minor)}
 @Test fun noBalanceAsAmount(){assertTrue(BankParser.parse("Available balance ILS 1000") is BankResult.Review)}
 @Test fun neverAutoAmbiguous(){assertTrue(BankParser.parse("Purchase ILS 10.00 USD 12.00") is BankResult.Review);assertTrue(BankParser.parse("Transfer ILS 50.00") is BankResult.Review)}
 @Test fun sensitiveBeforeStorage(){listOf("Your OTP is 123456","رمز التحقق ١٢٣٤","קוד אימות 123456","Your verification code is 123456","Special offer 50% off").forEach{assertTrue(BankParser.sensitive(it))}}
 @Test fun preservesDistinctDeliveries(){assertEquals(BankParser.eventId("BANK",1,"Purchase ILS 10"),BankParser.eventId("bank",1,"Purchase ILS 10"));assertNotEquals(BankParser.eventId("BANK",1,"Purchase ILS 10"),BankParser.eventId("BANK",2,"Purchase ILS 10"))}
 @Test fun feeSeparate(){val p=BankParser.parse("Purchase ILS 10.00 at SHOP. Fee ILS 1.00") as BankResult.Candidate;assertEquals(1000L,p.amount.minor);assertEquals(100L,p.fee!!.minor)}
}
