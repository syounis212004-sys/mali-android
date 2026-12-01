package app.mali
import app.mali.data.*
import app.mali.sms.*
import app.mali.ledger.Kind
import app.mali.money.*
import java.util.UUID
class BankEngine(private val repo:JournalRepository,private val bank:BankRepository){
 suspend fun accept(s:IncomingSms){
  val snap=repo.snapshot()
  val sender=snap.senders.singleOrNull{it.id==BankParser.sender(s.sender)}?:return
  if(BankParser.sensitive(s.body)||s.body.length !in 1..4096)return
  val key=BankParser.eventId(s.sender,s.date,s.body)
  if(snap.sms.any{it.id==key})return
  val templateKey=BankParser.template(s.sender,s.body)
  if(snap.rules.any{it.id==templateKey}){
   bank.capture(BankEvent(key,sender.id,null,s.date,"IGNORED","rule"));return
  }
  val parsed=BankParser.parse(s.body)
  if(parsed==BankResult.Ignored)return
  val a=snap.accounts.singleOrNull{it.id==sender.accountId}
  val template=snap.templates.singleOrNull{it.id==templateKey&&it.sender==sender.id}
  val reason=when(parsed){
   is BankResult.Review->parsed.reason
   is BankResult.Candidate->when{
    a==null->"account"
    a.currency!=parsed.amount.currency.name->"currency"
    sender.suffix!=null&&parsed.suffix!=sender.suffix->"account suffix"
    parsed.fee!=null->"fee review"
    parsed.reference==null->"reference missing"
    else->"confirm template"
   }
   else->"review"
  }
  val event=BankEvent(key,sender.id,s.body,s.date,reason=reason)
  if(!bank.capture(event))return
  if(parsed is BankResult.Candidate&&a!=null&&sender.auto&&template?.auto==true&&reason=="confirm template"&&parsed.balance==null){
   confirm(event,a,parsed.amount,parsed.income,parsed.merchant.ifBlank{"Bank transaction"},template.category,false)
  }
 }
 suspend fun confirm(e:BankEvent,a:Account,amount:Money,income:Boolean,title:String,category:String,learn:Boolean,opening:Boolean=false):Boolean{
  require(amount.currency.name==a.currency&&amount.minor>0)
  val p=e.body?.let(BankParser::parse) as? BankResult.Candidate
  val matches=p!=null&&p.amount==amount&&p.income==income
  val ref=p?.reference?.takeIf{matches}?.let{BankParser.referenceId(e.sender,a.id,it)}
  val entry=Entry(UUID.randomUUID().toString(),a.id,null,if(income)Kind.INCOME.name else Kind.EXPENSE.name,a.currency,amount.minor,title.take(150),category.take(100),e.received,e.id)
  val fee=p?.fee?.takeIf{matches&&it.minor>0}?.let{Entry(UUID.randomUUID().toString(),a.id,null,Kind.EXPENSE.name,a.currency,it.minor,"Bank fee","Bank fees",e.received,e.id+":fee")}
  val template=if(learn&&matches&&e.body!=null)BankTemplate(BankParser.template(e.sender,checkNotNull(e.body)),e.sender,category,true)else null
  val balance=p?.balance
  val suggested=if(opening&&matches&&balance!=null&&p?.fee==null){
   val signed=if(income)amount.minor else -amount.minor
   val initial=Math.subtractExact(balance.minor,signed)
   Entry(UUID.randomUUID().toString(),a.id,null,Kind.OPENING.name,a.currency,initial,"Opening balance from confirmed SMS","",e.received)
  }else null
  return bank.confirm(e.id,entry,fee,ref,template,suggested,p?.balance?.takeIf{matches}?.minor)
 }
}
