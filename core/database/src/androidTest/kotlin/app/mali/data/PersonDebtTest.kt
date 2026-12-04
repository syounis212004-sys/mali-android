package app.mali.data
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import app.mali.money.*
@RunWith(AndroidJUnit4::class)
class PersonDebtTest{
 @Test fun namesMergeByDefaultAndDebtsRemainSeparate()=runBlocking{
  val ctx=InstrumentationRegistry.getInstrumentation().targetContext;val file="people-"+System.nanoTime()+".db";val db=MaliDatabase.open(ctx,ByteArray(32){8},file)
  try{
   val r=JournalRepository(db);val x=LedgerExtras(db);val c=Currency.ILS;val a=Account("a","Cash","ILS","CASH")
   r.addAccount(a,Entry("opening","a",null,"OPENING","ILS",10000,"Opening","",1))
   val key=PersonIdentity.key("مستفيد تجريبي")
   assertEquals(key,PersonIdentity.key(" مستفيد   تجريبي "))
   assertNotEquals(key,PersonIdentity.separate("مستفيد تجريبي","other"))
   x.personDebt("مستفيد تجريبي",key,"a",Money(c,3000),"LEND")
   x.personDebt("مستفيد تجريبي",key,"a",Money(c,2000),"BORROW")
   x.personDebt("مستفيد تجريبي",key,"a",Money(c,1000),"COLLECT")
   val s=r.snapshot();assertEquals(10000L,s.balance(a).minor)
   assertEquals(2000L,s.balance(s.accounts.single{it.id.endsWith(":R")}).minor)
   assertEquals(-2000L,s.balance(s.accounts.single{it.id.endsWith(":P")}).minor)
   assertTrue(runCatching{x.personDebt("مستفيد تجريبي",key,"a",Money(c,3000),"REPAY")}.isFailure)
  }finally{db.close();ctx.deleteDatabase(file)}
 }
}
