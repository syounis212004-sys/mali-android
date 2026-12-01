package app.mali.data
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import app.mali.money.Currency
import app.mali.money.Money
import app.mali.ledger.Journal
import app.mali.ledger.Kind
import app.mali.ledger.Ledger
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

 @Test fun exactLedgerBoundsAndOverflow(){
  val c=Currency.ILS
  fun income(id:String,n:Long)=Journal.create(id,"a",null,Kind.INCOME,Money(c,n))
  fun expense(id:String,n:Long)=Journal.create(id,"a",null,Kind.EXPENSE,Money(c,n))
  val max=income("max",Long.MAX_VALUE);val one=income("one",1)
  val minParts=listOf(expense("max-negative",Long.MAX_VALUE),expense("one-negative",1))
  assertEquals(Long.MAX_VALUE,Ledger.total(Kind.INCOME,c,listOf(max)).minor)
  assertEquals(Long.MIN_VALUE,Ledger.balance("a",c,minParts).minor)
  assertEquals(Long.MAX_VALUE,Ledger.balance("a",c,listOf(max,one,expense("offset",1))).minor)
  assertTrue(runCatching{Ledger.total(Kind.INCOME,c,listOf(max,one))}.exceptionOrNull() is ArithmeticException)
  assertTrue(runCatching{Ledger.balance("a",c,minParts+expense("extra",1))}.exceptionOrNull() is ArithmeticException)
 }
}
