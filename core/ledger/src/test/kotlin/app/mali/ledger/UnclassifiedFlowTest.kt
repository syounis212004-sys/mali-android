package app.mali.ledger
import app.mali.money.*
import org.junit.Test
import org.junit.Assert.*
class UnclassifiedFlowTest{
 private val c=Currency.ILS
 private fun j(id:String,kind:String,minor:Long,account:String="bank",other:String?=null)=Journal.create(id,account,other,Kind.valueOf(kind),Money(c,minor))
 @Test fun unclassifiedChangesBalanceWithoutIncomeOrExpense(){
  val open=j("1","OPENING",40000)
  val out=j("2","UNCLASSIFIED_OUT",5000)
  val inc=j("3","UNCLASSIFIED_IN",10000)
  assertEquals(35000L,Ledger.balance("bank",c,listOf(open,out)).minor)
  assertEquals(45000L,Ledger.balance("bank",c,listOf(open,out,inc)).minor)
  assertEquals(0L,Ledger.total(Kind.EXPENSE,c,listOf(out,inc)).minor)
  assertEquals(0L,Ledger.total(Kind.INCOME,c,listOf(out,inc)).minor)
  assertEquals(5000L,Ledger.total(Kind.valueOf("UNCLASSIFIED_OUT"),c,listOf(out,inc)).minor)
  assertEquals(10000L,Ledger.total(Kind.valueOf("UNCLASSIFIED_IN"),c,listOf(out,inc)).minor)
 }
 @Test fun adjustmentIsSignedAndSeparate(){
  val open=j("1","OPENING",128500)
  val adj=j("2","BALANCE_ADJUSTMENT",-3500)
  assertEquals(125000L,Ledger.balance("bank",c,listOf(open,adj)).minor)
  assertEquals(0L,Ledger.total(Kind.EXPENSE,c,listOf(adj)).minor)
  assertEquals(0L,Ledger.total(Kind.INCOME,c,listOf(adj)).minor)
  assertEquals(128500L,Ledger.balance("bank",c,listOf(open,adj,j("3","BALANCE_ADJUSTMENT",3500))).minor)
 }
 @Test fun invalidAmountsRejected(){
  for((kind,n) in listOf("BALANCE_ADJUSTMENT" to 0L,"UNCLASSIFIED_OUT" to -1L,"UNCLASSIFIED_IN" to 0L,"BALANCE_ADJUSTMENT" to Long.MIN_VALUE))assertTrue(runCatching{j("bad",kind,n)}.isFailure)
 }
 @Test fun cashExchangeFeeOnlyIsExpense(){
  val transfer=j("1","TRANSFER",8000,other="cash");val fee=j("2","EXPENSE",2000)
  assertEquals(-10000L,Ledger.balance("bank",c,listOf(transfer,fee)).minor)
  assertEquals(8000L,Ledger.balance("cash",c,listOf(transfer,fee)).minor)
  assertEquals(2000L,Ledger.total(Kind.EXPENSE,c,listOf(transfer,fee)).minor)
 }
}
