package app.mali
import app.mali.data.*
import app.mali.ledger.Ledger
import app.mali.sms.*
import app.mali.money.*

/** Locally learned direction only; no extra private message copies or executable rules. */
object VerifiedDirection {
 fun candidate(body:String,income:Boolean):BankResult.Candidate? {
  val original=BankParser.parse(body)
  if(original !is BankResult.Review||original.reason!="direction"||!BankParser.eligible(body)||BankParser.isExceptional(body))return null
  val p=BankParser.parse((if(income)"Received " else "Purchase ")+body) as? BankResult.Candidate?:return null
  return p.takeIf{it.income==income&&!it.transfer&&!it.refund&&it.fee==null&&!it.reference.isNullOrBlank()&&it.balance!=null}
 }
 fun proves(s:Snapshot,a:Account,at:Long,p:BankResult.Candidate):Boolean {
  if(at<a.startAt||p.amount.currency.name!=a.currency||p.balance==null)return false
  val entries=s.activeEntries
  if(entries.any{it.date==at&&it.kind!="OPENING"&&it.journal().postings.any{leg->leg.accountId==a.id}})return false
  if(entries.none{it.date<at&&it.journal().postings.any{leg->leg.accountId==a.id}})return false
  return runCatching{
   val before=Ledger.balance(a.id,p.amount.currency,entries.filter{it.date<at||it.date==at&&it.kind=="OPENING"}.map{it.journal()})
   before+(if(p.income)p.amount else -p.amount)==p.balance
  }.getOrDefault(false)
 }
 fun learn(s:Snapshot,sender:String,channel:String,body:String,at:Long):BankResult.Candidate?{
  val key=BankParser.template(sender,body)
  val normalized=BankParser.sender(sender)
  if(s.rules.any{it.id==key}||s.templates.any{it.id==key&&it.blocked})return null
  val candidates=listOfNotNull(candidate(body,true),candidate(body,false)).filter{p->
   val link=BankEngine.mapping(s,sender,p,channel)?.takeIf{it.auto}?:return@filter false
   val a=s.accounts.singleOrNull{it.id==link.accountId}?:return@filter false
   if(!proves(s,a,at,p))return@filter false
   val ref=BankParser.referenceId("ACCOUNT",a.id,checkNotNull(p.reference))
   val evidence=s.sms.asSequence().filter{it.status=="POSTED"&&it.reason.isEmpty()&&it.sender==normalized&&it.channel==channel&&it.received<at&&it.referenceKey!=null&&it.referenceKey!=ref}
    .mapNotNull{e->
     val raw=e.body?:return@mapNotNull null
     if(BankParser.template(sender,raw)!=key)return@mapNotNull null
     val old=candidate(raw,p.income)?:return@mapNotNull null
     val entry=s.activeEntries.singleOrNull{it.id==e.entryId&&it.source==e.id&&it.accountId==a.id&&it.kind==(if(p.income)"INCOME" else "EXPENSE")&&it.currency==a.currency&&it.minor==old.amount.minor}?:return@mapNotNull null
     if(s.revisions.any{it.entryId==entry.id}||s.entries.any{it.source==e.id+":fee"}||old.amount.currency!=p.amount.currency||e.referenceKey!=BankParser.referenceId("ACCOUNT",a.id,checkNotNull(old.reference)))return@mapNotNull null
     val historical=runCatching{Ledger.balance(a.id,p.amount.currency,s.activeEntries.filter{it.date<=e.received}.map{it.journal()})}.getOrNull()
     if(historical!=old.balance)return@mapNotNull null
     e.referenceKey
    }.distinct().take(2).count()
   evidence>=2
  }
  return candidates.singleOrNull()
 }
}
