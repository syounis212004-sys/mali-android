package app.mali.data
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
@RunWith(AndroidJUnit4::class)
class ReviewCountTest{
 @Test fun countsUniqueUnresolvedEventsOnly()=runBlocking{
  val ctx=InstrumentationRegistry.getInstrumentation().targetContext
  val name="test-review-count-"+System.nanoTime()+".db"
  val db=MaliDatabase.open(ctx,ByteArray(32){(it+1).toByte()},name)
  try{
   val bank=BankRepository(db)
   repeat(5){i->assertTrue(bank.capture(BankEvent(i.toString().repeat(64),"DEMO",null,i.toLong())))}
   assertEquals(5,bank.unresolvedCount())
   assertFalse(bank.capture(BankEvent("0".repeat(64),"DEMO",null,0)))
   assertEquals(5,bank.unresolvedCount())
   bank.ignore("0".repeat(64),null)
   assertEquals(4,bank.unresolvedCount())
  }finally{db.close();ctx.deleteDatabase(name)}
 }
}
