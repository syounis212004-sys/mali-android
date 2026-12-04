package app.mali.data
import app.mali.money.*
import app.mali.ledger.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
@RunWith(AndroidJUnit4::class)
class CashExchangeTest{
 @Test fun existingDebitIsReusedAndFeeOnlyIsExpense()=runBlocking{
  val ctx=InstrumentationRegistry.getInstrumentation().targetContext
  val name="test-cash-"+System.nanoTime()+".db";val db=MaliDatabase.open(ctx,ByteArray(32){(it+1).toByte()},name)
  try{
   val repo=JournalRepository(db);val bank=BankRepository(db);val extra=LedgerExtras(db);val c=Currency.ILS
   val a=Account("a","Bank","ILS","BANK");val b=Account("b","Cash","ILS","CASH")
   repo.addAccount(a,null);repo.addAccount(b,null)
   val source="a".repeat(64);val now=System.currentTimeMillis()
   bank.capture(BankEvent(source,"DEMO",null,now))
   assertTrue(bank.confirm(source,Entry("debit","a",null,"UNCLASSIFIED_OUT","ILS",10000,"Transfer","",now,source),null,"demo-ref",emptyList()))
   extra.recordCashExchange("a","b",Money(c,10000),Money(c,8000),"debit")
   val s=repo.snapshot()
   assertEquals(2,s.activeEntries.size);assertEquals(-10000L,s.balance(a).minor);assertEquals(8000L,s.balance(b).minor)
   assertEquals(2000L,Ledger.total(Kind.EXPENSE,c,s.activeEntries.map{it.journal()}).minor)
   assertTrue(runCatching{extra.recordCashExchange("a","b",Money(c,10000),Money(c,8000),"debit")}.isFailure)
   assertEquals(s,repo.snapshot())
   val next="b".repeat(64);bank.capture(BankEvent(next,"DEMO",null,now+1))
   assertFalse(bank.confirm(next,Entry("other","a",null,"UNCLASSIFIED_OUT","ILS",10000,"Transfer","",now+1,next),null,"demo-ref",emptyList()))
   assertEquals("DUPLICATE",repo.snapshot().sms.single{it.id==next}.status)
  }finally{db.close();ctx.deleteDatabase(name)}
 }
}
