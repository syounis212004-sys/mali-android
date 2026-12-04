package app.mali.data
import app.mali.money.Currency
import app.mali.ledger.Kind
import app.mali.ledger.Ledger
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
@RunWith(AndroidJUnit4::class)
class LinkedTransferTest{
 @Test fun twoBookedLegsLinkWithoutDuplicateMoney()=runBlocking{
  val ctx=InstrumentationRegistry.getInstrumentation().targetContext
  val name="test-link-"+System.nanoTime()+".db"
  val db=MaliDatabase.open(ctx,ByteArray(32){(it+1).toByte()},name)
  try{
   val repo=JournalRepository(db);val bank=BankRepository(db)
   val a=Account("a","A","ILS","BANK");val b=Account("b","B","ILS","WALLET")
   repo.addAccount(a,null);repo.addAccount(b,null)
   val out="a".repeat(64);val incoming="b".repeat(64)
   bank.capture(BankEvent(out,"DEMO",null,1));bank.capture(BankEvent(incoming,"DEMO",null,2))
   assertTrue(bank.confirm(out,Entry("debit","a",null,"UNCLASSIFIED_OUT","ILS",5000,"Transfer","",1,out),null,"ref-a",emptyList()))
   assertTrue(bank.confirm(incoming,Entry("credit","b",null,"UNCLASSIFIED_IN","ILS",5000,"Transfer","",2,incoming),null,"ref-b",emptyList()))
   assertTrue(bank.linkPostedTransfer(out,incoming))
   assertFalse(bank.linkPostedTransfer(out,incoming))
   val s=repo.snapshot()
   assertEquals(2,s.activeEntries.size);assertEquals(-5000L,s.balance(a).minor);assertEquals(5000L,s.balance(b).minor)
   assertEquals(0L,Ledger.total(Kind.UNCLASSIFIED_OUT,Currency.ILS,s.activeEntries.map{it.journal()}).minor)
   assertEquals(2,s.revisions.size)
   JournalRepository.validateSnapshot(s)
  }finally{db.close();ctx.deleteDatabase(name)}
 }
}
