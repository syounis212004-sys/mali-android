package app.mali.data
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
@RunWith(AndroidJUnit4::class)
class StatementEvidenceTest{
 @Test fun laterBankEvidenceDoesNotDebitAgain()=runBlocking{
  val ctx=InstrumentationRegistry.getInstrumentation().targetContext
  val name="statement-evidence-"+System.nanoTime()+".db";val db=MaliDatabase.open(ctx,ByteArray(32){7},name)
  try{
   val repo=JournalRepository(db);val bank=BankRepository(db)
   val a=Account("a","Demo","ILS","BANK");repo.addAccount(a,null)
   val ref="a".repeat(64);val event="b".repeat(64);val now=System.currentTimeMillis()
   val entry=Entry("entry","a",null,"UNCLASSIFIED_OUT","ILS",1000,"Demo","",now,"statement:"+ref)
   repo.post(entry);bank.capture(BankEvent(event,"DEMO",null,now))
   assertTrue(bank.linkStatementEvidence(event,"entry",ref,"a",1000,false))
   assertFalse(bank.linkStatementEvidence(event,"entry",ref,"a",1000,false))
   val s=repo.snapshot();assertEquals(-1000L,s.balance(a).minor);assertEquals(1,s.activeEntries.size);assertEquals("DUPLICATE",s.sms.single().status)
  }finally{db.close();ctx.deleteDatabase(name)}
 }
}
