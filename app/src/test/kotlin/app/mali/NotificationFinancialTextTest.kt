package app.mali
import org.junit.Test
import org.junit.Assert.*
class NotificationFinancialTextTest{
 @Test fun selectsClearFinancialText(){assertEquals("Purchase ILS 20.00. Ref: DEMO01",NotificationFinancialText.select(listOf("Demo Bank","Purchase ILS 20.00. Ref: DEMO01")))}
 @Test fun rejectsSensitiveField(){assertNull(NotificationFinancialText.select(listOf("Purchase ILS 20.00","Your OTP is 123456")))}
 @Test fun conflictingTransactionsNotMerged(){assertNull(NotificationFinancialText.select(listOf("Purchase ILS 20.00","Purchase ILS 30.00")))}
}
