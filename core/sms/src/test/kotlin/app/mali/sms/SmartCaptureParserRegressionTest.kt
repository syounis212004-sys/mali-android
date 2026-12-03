package app.mali.sms
import org.junit.Test
import org.junit.Assert.*
class SmartCaptureParserRegressionTest {
 @Test fun cancelledWithoutHamza(){assertTrue(BankParser.isExceptional("تم الغاء شراء ILS 50.00 لدى متجر تجريبي"));assertTrue(BankParser.parse("تم الغاء شراء ILS 50.00 لدى متجر تجريبي") is BankResult.Review)}
 @Test fun neverCaptureSensitive(){assertFalse(BankParser.eligible("تم خصم ILS 10.00. لا تشارك الرمز 123456"))}
 @Test fun negativeFee(){assertTrue(BankParser.parse("تم خصم ILS 10.00. عمولة ILS -1.00") is BankResult.Review)}
 @Test fun localCurrencyAndPayment(){val p=BankParser.parse("تم دفع 20.50 شيقل لدى متجر تجريبي. الرصيد 100.00 شيقل") as BankResult.Candidate;assertEquals(2050L,p.amount.minor);assertEquals(10000L,p.balance!!.minor)}
 @Test fun merchantStopsBeforeReference(){assertEquals("DEMO",(BankParser.parse("Purchase ILS 10.00 at DEMO Ref: ABC123") as BankResult.Candidate).merchant)}
 @Test fun walletPrefix(){val p=BankParser.parse("عزيزي العميل، تم تحويل مبلغ ILS 12.50 الى مستفيد تجريبي رصيدك الحالي ILS 187.50") as BankResult.Candidate;assertEquals("مستفيد تجريبي",p.merchant);assertFalse(p.income)}
 @Test fun zeroFeeIsNotExpense(){assertNull((BankParser.parse("Purchase ILS 10.00. Fee ILS 0.00") as BankResult.Candidate).fee)}
}
