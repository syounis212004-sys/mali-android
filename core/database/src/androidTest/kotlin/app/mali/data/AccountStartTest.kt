package app.mali.data
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
@RunWith(AndroidJUnit4::class)
class AccountStartTest{
 @Test fun explicitStartRejectsEarlierEntriesAndTransferDestination()=runBlocking{
  val ctx=InstrumentationRegistry.getInstrumentation().targetContext
  val name="test-start-"+System.nanoTime()+".db"
  val db=MaliDatabase.open(ctx,ByteArray(32){7},name)
  try{
   val r=JournalRepository(db)
   val a=Account("a","A","ILS","BANK",1000L);val b=Account("b","B","ILS","CASH",2000L)
   r.addAccount(a,Entry("open","a",null,"OPENING","ILS",10000,"Opening","",1000L));r.addAccount(b,null)
   assertTrue(runCatching{r.post(Entry("old","a",null,"EXPENSE","ILS",10,"Old","",999L))}.isFailure)
   assertTrue(runCatching{r.post(Entry("old-transfer","a","b","TRANSFER","ILS",10,"Old","",1500L))}.isFailure)
   assertTrue(r.post(Entry("new","a",null,"EXPENSE","ILS",100,"New","",2000L)))
   assertEquals(9900L,r.snapshot().balance(a).minor)
   assertEquals(1000L,r.snapshot().accounts.single{it.id=="a"}.startAt)
   JournalRepository.validateSnapshot(r.snapshot())
  }finally{db.close();ctx.deleteDatabase(name)}
 }
}
