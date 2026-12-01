package app.mali.data
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
@RunWith(AndroidJUnit4::class)
class VaultLedgerTest{
 @Test fun encryptedLedgerPersistsAndDeduplicates()=runBlocking{
  val ctx=InstrumentationRegistry.getInstrumentation().targetContext
  val name="test-encrypted-"+System.nanoTime()+".db";val key=ByteArray(32){(it+1).toByte()}
  var db=MaliDatabase.open(ctx,key,name)
  try{
   var r=JournalRepository(db)
   val a=Account("test-account","Synthetic","ILS","BANK")
   r.addAccount(a,Entry("opening",a.id,null,"OPENING","ILS",10000,"Opening","",1))
   val e=Entry("expense",a.id,null,"EXPENSE","ILS",4550,"Synthetic expense","Food",2,"event-1")
   assertTrue(r.post(e));assertFalse(r.post(e.copy(id="duplicate")))
   assertEquals(5450L,r.snapshot().balance(a).minor)
   db.close()
   val bytes=ctx.getDatabasePath(name).readBytes()
   assertFalse(bytes.take(16).toByteArray().decodeToString().startsWith("SQLite format 3"))
   assertFalse(bytes.decodeToString().contains("Synthetic expense"))
   db=MaliDatabase.open(ctx,key,name);r=JournalRepository(db);assertEquals(5450L,r.snapshot().balance(a).minor)
  }finally{db.close();ctx.deleteDatabase(name)}
 }
}
