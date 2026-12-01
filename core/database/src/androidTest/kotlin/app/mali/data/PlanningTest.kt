package app.mali.data
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.mali.money.*
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.time.LocalDate
@RunWith(AndroidJUnit4::class)
class PlanningTest{
 @Test fun savingsAndPaymentsDoNotDoubleCount()=runBlocking{
  val ctx=InstrumentationRegistry.getInstrumentation().targetContext;val name="test-plan-"+System.nanoTime()+".db";val db=MaliDatabase.open(ctx,ByteArray(32){9},name)
  try{
   val repo=JournalRepository(db);val planner=PlanningRepository(db);val a=Account("a","Synthetic","ILS","BANK");val d=Account("d","Debt","ILS","DEBT")
   repo.addAccount(a,Entry("open","a",null,"OPENING","ILS",10000,"Open","",1));repo.addAccount(d,Entry("debt","d",null,"OPENING","ILS",-3000,"Debt","",1))
   planner.schedule("Goal","GOAL",a,null,Money(Currency.ILS,5000),LocalDate.now(),"",1,false)
   val goal=repo.snapshot().plans.single();planner.allocate(goal.id,3000);var s=repo.snapshot()
   assertEquals(10000L,s.balance(a).minor);assertEquals(7000L,Planning.available(s,a).minor)
   assertTrue(runCatching{planner.schedule("Excess","DEBT",a,d,Money(Currency.ILS,3001),LocalDate.now(),"",3,true)}.isFailure)
   planner.schedule("Debt","DEBT",a,d,Money(Currency.ILS,3000),LocalDate.now(),"",3,true)
   s=repo.snapshot();val due=s.plans.first{it.kind=="DEBT"};planner.pay(due.id,500)
   s=repo.snapshot();assertEquals(9500L,s.balance(a).minor);assertEquals(-2500L,s.balance(d).minor);assertEquals(500L,Planning.remaining(s,due));assertEquals(7000L,Planning.forecast(s,a,LocalDate.now().plusMonths(4)).minor)
   assertTrue(runCatching{planner.pay(due.id,501)}.isFailure);JournalRepository.validateSnapshot(s);repo.merge(s);assertEquals(s.plans.toSet(),repo.snapshot().plans.toSet())
  }finally{db.close();ctx.deleteDatabase(name)}
 }
}
