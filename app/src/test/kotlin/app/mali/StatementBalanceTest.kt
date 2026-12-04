package app.mali
import app.mali.ledger.*
import app.mali.money.*
import org.junit.Test
import org.junit.Assert.*
import java.time.LocalDate
class StatementBalanceTest{
 @Test fun checksBothOrdersAndDoesNotInventBalances(){
  val c=Currency.ILS;val day=LocalDate.of(2026,12,1)
  val a=StatementRow(1,day,Money(c,-1000),null,Money(c,9000),"")
  val b=StatementRow(2,day.plusDays(1),Money(c,-500),null,Money(c,8500),"")
  assertEquals(StatementBalanceCheck(1,emptyList(),true),StatementBalances.inspect(listOf(a,b)))
  assertEquals(StatementBalanceCheck(1,emptyList(),true),StatementBalances.inspect(listOf(b,a)))
  assertEquals(listOf(2),StatementBalances.inspect(listOf(a,b.copy(balance=Money(c,8600)))).inconsistent)
  assertEquals(0,StatementBalances.inspect(listOf(a,b.copy(balance=null))).checked)
 }
}
