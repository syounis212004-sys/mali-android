package app.mali.data
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import app.mali.money.*
@RunWith(AndroidJUnit4::class)
class DebtLinkTest{
 @Test fun linksBothDirectionsWithoutDoublePosting()=runBlocking{
  val ctx=InstrumentationRegistry.getInstrumentation().targetContext;val file="debt-link-"+System.nanoTime()+".db";val db=MaliDatabase.open(ctx,ByteArray(32){8},file)
  try{
   val r=JournalRepository(db);val x=LedgerExtras(db);val c=Currency.ILS;val a=Account("a","Bank","ILS","BANK");val now=System.currentTimeMillis()
   r.addAccount(a,Entry("opening","a",null,"OPENING","ILS",10000,"Opening","",1))
   val key=PersonIdentity.key("Demo")
   r.post(Entry("out","a",null,"UNCLASSIFIED_OUT","ILS",3000,"Demo","",now,personKey=key,personName="Demo"))
   assertTrue(runCatching{x.personDebt("Demo",key,"a",Money(c,3000),"LEND")}.isFailure)
   x.personDebt("Demo",key,"a",Money(c,3000),"LEND","out")
   assertEquals(7000L,r.snapshot().balance(a).minor)
   r.post(Entry("in","a",null,"UNCLASSIFIED_IN","ILS",1000,"Demo","",now+1,personKey=key,personName="Demo"))
   x.personDebt("Demo",key,"a",Money(c,1000),"COLLECT","in")
   val s=r.snapshot()
   assertEquals(8000L,s.balance(a).minor)
   assertEquals(2000L,s.balance(s.accounts.single{it.id.endsWith(":R")}).minor)
   assertEquals(3,s.activeEntries.size)
   assertEquals(2,s.revisions.size)
   JournalRepository.validateSnapshot(s)
  }finally{db.close();ctx.deleteDatabase(file)}
 }
}
