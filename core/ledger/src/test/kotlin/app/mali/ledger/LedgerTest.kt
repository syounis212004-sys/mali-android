package app.mali.ledger
import app.mali.money.*
import org.junit.Assert.*
import org.junit.Test
class LedgerTest {
 @Test fun expenseLowersAsset(){
  val open=Journal.create("1","a",null,Kind.OPENING,Money(Currency.ILS,10000))
  val spent=Journal.create("2","a",null,Kind.EXPENSE,Money(Currency.ILS,4550))
  assertEquals(5450L,Ledger.balance("a",Currency.ILS,listOf(open,spent)).minor)
 }
 @Test fun transferDoesNotCreateIncome(){
  val transfer=Journal.create("1","a","b",Kind.TRANSFER,Money(Currency.ILS,2000))
  assertEquals(-2000L,Ledger.balance("a",Currency.ILS,listOf(transfer)).minor)
  assertEquals(2000L,Ledger.balance("b",Currency.ILS,listOf(transfer)).minor)
  assertEquals(0L,Ledger.total(Kind.EXPENSE,Currency.ILS,listOf(transfer)).minor)
 }
 @Test(expected=IllegalArgumentException::class) fun unbalancedJournalRejected(){Journal("1",Kind.EXPENSE,Money(Currency.ILS,1),listOf(Posting("a",Money(Currency.ILS,1))))}
 @Test(expected=IllegalArgumentException::class) fun negativeExpenseRejected(){Journal.create("1","a",null,Kind.EXPENSE,Money(Currency.ILS,-1))}
}
