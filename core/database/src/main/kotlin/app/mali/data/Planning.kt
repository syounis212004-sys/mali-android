package app.mali.data
import androidx.room.*
import app.mali.ledger.*
import app.mali.money.*
import java.time.*
import java.util.UUID
import java.math.BigInteger
@Entity(tableName="plan_items")
data class PlanItem(@PrimaryKey val id:String,val title:String,val kind:String,val accountId:String,val otherId:String?,val minor:Long,val due:String,val category:String,val allocated:Long=0)
@Entity(tableName="plan_payments",indices=[Index("planId"),Index(value=["entryId"],unique=true)])
data class PlanPayment(@PrimaryKey val id:String,val planId:String,val entryId:String)
@Entity(tableName="budget_policies")
data class BudgetPolicy(@PrimaryKey val id:String,val startDay:Int,val rollover:Boolean,val warning:Int,val effective:String)
object Planning{
 fun paid(s:Snapshot,p:PlanItem):Long=s.planPayments.filter{it.planId==p.id}.fold(0L){a,x->Math.addExact(a,s.activeEntries.firstOrNull{it.id==x.entryId}?.minor?:0L)}
 fun remaining(s:Snapshot,p:PlanItem)=Math.subtractExact(p.minor,if(p.kind=="GOAL")p.allocated else paid(s,p)).coerceAtLeast(0)
 fun reserved(s:Snapshot,a:Account):Long=s.plans.filter{it.accountId==a.id&&it.kind=="GOAL"}.fold(0L){x,p->Math.addExact(x,p.allocated)}
 fun available(s:Snapshot,a:Account)=Money(Currency.valueOf(a.currency),Math.subtractExact(s.balance(a).minor,reserved(s,a)))
 fun day(e:Entry)=Instant.ofEpochMilli(e.date).atZone(ZoneId.systemDefault()).toLocalDate()
 fun spending(s:Snapshot,b:Budget,start:LocalDate,end:LocalDate):Long{
  return s.activeEntries.filter{it.currency==b.currency&&it.kind in listOf("EXPENSE","REFUND")&&day(it)>=start&&day(it)<end}.fold(0L){sum,e->
   val splits=s.splits.filter{it.entryId==e.id}
   val n=if(b.category=="*")e.minor else if(splits.isNotEmpty())splits.filter{it.category==b.category}.fold(0L){a,p->Math.addExact(a,p.minor)}else if(e.category==b.category)e.minor else 0
   Math.addExact(sum,if(e.kind=="REFUND")-n else n)
  }
 }
 data class BudgetState(val period:FinancialPeriod,val limit:Long,val spent:Long,val warning:Int)
 fun budget(s:Snapshot,b:Budget,today:LocalDate):BudgetState{
  val rule=s.budgetPolicies.firstOrNull{it.id==b.id}
  val period=PlanningMath.period(today,rule?.startDay?:1)
  var limit=b.minor
  if(rule?.rollover==true){
   var start=PlanningMath.period(LocalDate.parse(rule.effective),rule.startDay).start
   var iterations=0
   while(start<period.start&&iterations++<120){
    val p=PlanningMath.period(start,rule.startDay)
    limit=Math.addExact(b.minor,PlanningMath.carry(limit,spending(s,b,p.start,p.endExclusive),true))
    start=p.endExclusive
   }
   require(start>=period.start){"Rollover history exceeds supported range"}
  }
  return BudgetState(period,limit,spending(s,b,period.start,period.endExclusive),rule?.warning?:80)
 }
 fun forecast(s:Snapshot,a:Account,through:LocalDate):Money{
  val n=s.plans.filter{it.kind!="GOAL"&&LocalDate.parse(it.due)<=through}.fold(BigInteger.valueOf(s.balance(a).minor)){sum,p->
   val rest=BigInteger.valueOf(remaining(s,p))
   when{p.kind=="INCOME"&&p.accountId==a.id->sum+rest;p.accountId==a.id->sum-rest;p.kind=="DEBT"&&p.otherId==a.id->sum+rest;else->sum}
  }
  require(n.bitLength()<=63);return Money(Currency.valueOf(a.currency),n.toLong())
 }
 fun validate(s:Snapshot){
  require(s.plans.size<=10000&&s.planPayments.size<=50000&&s.budgetPolicies.size<=1000)
  require(s.plans.map{it.id}.distinct().size==s.plans.size&&s.planPayments.map{it.id}.distinct().size==s.planPayments.size&&s.planPayments.map{it.entryId}.distinct().size==s.planPayments.size&&s.budgetPolicies.map{it.id}.distinct().size==s.budgetPolicies.size)
  s.plans.forEach{p->
   require(p.id.length in 1..100&&p.title.length in 1..150&&p.minor>0&&p.kind in setOf("GOAL","INCOME","EXPENSE","DEBT")&&p.category.length<=100)
   LocalDate.parse(p.due);val a=s.accounts.single{it.id==p.accountId}
   require(p.allocated in 0..p.minor)
   if(p.kind=="DEBT"){val b=s.accounts.single{it.id==p.otherId};require(b.type=="DEBT"&&a.id!=b.id&&a.currency==b.currency&&a.type!="DEBT")}else require(p.otherId==null)
   if(p.kind=="GOAL")require(a.type!="DEBT")else require(p.allocated==0L)
   require(paid(s,p)<=p.minor)
  }
  s.planPayments.forEach{x->val p=s.plans.single{it.id==x.planId};val e=s.entries.single{it.id==x.entryId};require(p.kind!="GOAL"&&e.accountId==p.accountId&&e.kind==when(p.kind){"DEBT"->"TRANSFER";else->p.kind}&&e.otherId==p.otherId&&e.source=="plan:"+x.id)}
  s.budgetPolicies.forEach{p->require(s.budgets.any{it.id==p.id}&&p.startDay in 1..31&&p.warning in 1..100);LocalDate.parse(p.effective)}
 }
}
class PlanningRepository(private val db:MaliDatabase){
 private val dao=db.dao();private val ledger=JournalRepository(db)
 private fun id()=UUID.randomUUID().toString()
 suspend fun schedule(title:String,kind:String,account:Account,other:Account?,total:Money,first:LocalDate,category:String,count:Int,divide:Boolean)=db.withTransaction{
  require(total.currency.name==account.currency&&count in 1..120&&total.minor>0)
  require(kind in setOf("GOAL","INCOME","EXPENSE","DEBT")&&(kind!="GOAL"||count==1))
  val amounts=if(divide)PlanningMath.installments(total.minor,count)else List(count){total.minor}
  val plans=PlanningMath.dates(first,count).mapIndexed{i,d->PlanItem(id(),title.trim(),kind,account.id,other?.id,amounts[i],d.toString(),category.trim())}
  val s=ledger.snapshot()
  if(kind=="DEBT"){
   val liability=s.accounts.single{it.id==other?.id}
   require(liability.type=="DEBT"&&liability.currency==account.currency)
   val existing=s.plans.filter{it.kind=="DEBT"&&it.otherId==liability.id}.fold(BigInteger.ZERO){sum,item->sum+BigInteger.valueOf(Planning.remaining(s,item))}
   val proposed=amounts.fold(existing){sum,n->sum+BigInteger.valueOf(n)}
   require(proposed<=BigInteger.valueOf(s.balance(liability).minor).negate()){"Installments exceed outstanding principal"}
  }
  Planning.validate(s.copy(plans=s.plans+plans));plans.forEach{dao.putPlan(it)}
 }
 suspend fun allocate(id:String,minor:Long)=db.withTransaction{
  val s=ledger.snapshot();val p=s.plans.single{it.id==id};require(p.kind=="GOAL"&&minor in 0..p.minor)
  val a=s.accounts.single{it.id==p.accountId}
  val others=Math.subtractExact(Planning.reserved(s,a),p.allocated)
  require(Math.addExact(others,minor)<=s.balance(a).minor.coerceAtLeast(0))
  dao.putPlan(p.copy(allocated=minor))
 }
 suspend fun pay(planId:String,minor:Long)=db.withTransaction{
  val s=ledger.snapshot();val p=s.plans.single{it.id==planId};require(p.kind!="GOAL"&&minor in 1..Planning.remaining(s,p))
  val a=s.accounts.single{it.id==p.accountId};if(p.kind=="DEBT"){val debt=s.accounts.single{it.id==p.otherId};require(BigInteger.valueOf(minor)<=BigInteger.valueOf(s.balance(debt).minor).negate())};val payment=id();val e=Entry(id(),a.id,p.otherId,if(p.kind=="DEBT")"TRANSFER" else p.kind,a.currency,minor,p.title,p.category,System.currentTimeMillis(),"plan:"+payment)
  check(ledger.post(e));dao.putPlanPayment(PlanPayment(payment,p.id,e.id))
 }
 suspend fun remove(id:String)=db.withTransaction{val s=ledger.snapshot();require(s.planPayments.none{it.planId==id});dao.removePlan(id)}
 suspend fun budgetPolicy(id:String,day:Int,rollover:Boolean,warning:Int)=db.withTransaction{
  val s=ledger.snapshot();require(s.budgets.any{it.id==id})
  val old=s.budgetPolicies.firstOrNull{it.id==id};val effective=if(old!=null&&old.startDay==day&&old.rollover==rollover)old.effective else LocalDate.now().toString()
  val p=BudgetPolicy(id,day,rollover,warning,effective)
  Planning.validate(s.copy(budgetPolicies=s.budgetPolicies.filter{it.id!=id}+p));dao.putBudgetPolicy(p)
 }
}
