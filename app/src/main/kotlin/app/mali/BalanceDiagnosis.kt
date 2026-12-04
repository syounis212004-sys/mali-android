package app.mali
import app.mali.data.*
import app.mali.money.*
import app.mali.ledger.Ledger
import java.math.BigInteger
data class BalanceAnchor(val date:Long,val reported:Money,val recorded:Money)
data class PendingBalanceMovement(val date:Long,val signed:Money?)
data class BalanceDiagnosis(val anchor:BalanceAnchor?,val pending:List<PendingBalanceMovement>,val exactSingle:List<PendingBalanceMovement>,val pendingSumMatches:Boolean){
 companion object{
  fun inspect(s:Snapshot,a:Account,delta:Long?):BalanceDiagnosis{
   val currency=Currency.valueOf(a.currency)
   val mapped=s.sms.mapNotNull{e->BankEngine.mapped(s,e)?.takeIf{it.account.id==a.id}}
   val last=mapped.filter{it.event.status=="POSTED"&&it.parsed.balance!=null}.maxByOrNull{it.event.received}
   val anchor=last?.let{m->runCatching{BalanceAnchor(m.event.received,checkNotNull(m.parsed.balance),Ledger.balance(a.id,currency,s.activeEntries.filter{it.date<=m.event.received}.map{it.journal()}))}.getOrNull()}
   val pending=s.sms.filter{e->e.status=="REVIEW"&&s.senders.any{it.enabled&&it.accountId==a.id&&it.address.trim().equals(e.sender.trim(),true)&&it.channel==e.channel}}.map{e->
    val m=BankEngine.mapped(s,e)?.takeIf{it.account.id==a.id}
    val p=m?.parsed
    val signed=if(p!=null&&p.fee==null&&!p.refund&&e.reason !in setOf("possible duplicate","pattern paused","manual review"))if(p.income)p.amount else -p.amount else null
    PendingBalanceMovement(e.received,signed)
   }.sortedByDescending{it.date}
   val values=pending.mapNotNull{it.signed}
   val sum=values.fold(BigInteger.ZERO){v,m->v+BigInteger.valueOf(m.minor)}
   return BalanceDiagnosis(anchor,pending,pending.filter{delta!=null&&delta!=0L&&it.signed?.minor==delta},delta!=null&&delta!=0L&&values.isNotEmpty()&&sum==BigInteger.valueOf(delta))
  }
 }
}
