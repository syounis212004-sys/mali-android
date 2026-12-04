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
class BalanceSettlementTest{
 @Test fun independentAdjustmentIsReversibleAndRejectsStalePreview()=runBlocking{
  val ctx=InstrumentationRegistry.getInstrumentation().targetContext
  val name="test-settle-"+System.nanoTime()+".db";val db=MaliDatabase.open(ctx,ByteArray(32){7},name)
  try{
   val r=JournalRepository(db);val x=LedgerExtras(db);val c=Currency.ILS
   val a=Account("a","A","ILS","BANK");r.addAccount(a,Entry("opening","a",null,"OPENING","ILS",128500,"Opening","",1))
   assertTrue(x.settleBalance("a",Money(c,128500),Money(c,125000)))
   val s=r.snapshot();assertEquals(125000L,s.balance(a).minor)
   val e=s.entries.single{it.kind=="BALANCE_ADJUSTMENT"};assertEquals(-3500L,e.minor)
   assertEquals(0L,Ledger.total(Kind.EXPENSE,c,s.activeEntries.map{it.journal()}).minor)
   assertTrue(runCatching{x.settleBalance("a",Money(c,128500),Money(c,125000))}.isFailure)
   assertFalse(x.settleBalance("a",Money(c,125000),Money(c,125000)))
   x.trash(e.id);assertEquals(128500L,r.snapshot().balance(a).minor)
  }finally{db.close();ctx.deleteDatabase(name)}
 }
}
