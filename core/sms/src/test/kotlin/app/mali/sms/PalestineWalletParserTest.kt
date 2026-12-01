package app.mali.sms
import app.mali.money.Currency
import org.junit.Test
import org.junit.Assert.*
class PalestineWalletParserTest{
 @Test fun outgoingWalletTransferSeparatesRecipientAndBalance(){
  // Synthetic values and fictional recipient; no actual bank SMS stored.
  val p=BankParser.parse("تم تحويل ILS 12.50 الى مستفيد تجريبي رصيدك الحالي ILS 187.50") as BankResult.Candidate
  assertTrue(p.transfer);assertFalse(p.income);assertEquals(Currency.ILS,p.amount.currency)
  assertEquals(1250L,p.amount.minor);assertEquals(18750L,p.balance!!.minor)
  assertEquals("مستفيد تجريبي",p.merchant);assertNull(p.reference)
 }
 @Test fun arabicDigitsAndAlefVariants(){
  val p=BankParser.parse("تم تحويل ILS ١٢٫٥٠ إلى مستفيد تجريبي رصيدك الحالي ILS ١٨٧٫٥٠") as BankResult.Candidate
  assertFalse(p.income);assertEquals(1250L,p.amount.minor);assertEquals(18750L,p.balance!!.minor)
 }
 @Test fun hypotheticalIncomingAndMissingDirection(){
  val p=BankParser.parse("تم تحويل ILS 20.00 من مرسل تجريبي رصيدك الحالي ILS 200.00") as BankResult.Candidate
  assertTrue(p.income);assertTrue(p.transfer);assertEquals("مرسل تجريبي",p.merchant)
  assertTrue(BankParser.parse("تم تحويل ILS 20.00 رصيدك الحالي ILS 200.00") is BankResult.Review)
 }
 @Test fun transferFailureAndOtpNeverPost(){
  assertTrue(BankParser.parse("فشل تحويل ILS 12.50 الى مستفيد تجريبي رصيدك الحالي ILS 187.50") is BankResult.Review)
  assertEquals(BankResult.Ignored,BankParser.parse("رمز التحقق 123456"))
 }
}
