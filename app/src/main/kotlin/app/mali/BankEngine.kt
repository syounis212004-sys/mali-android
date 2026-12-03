package app.mali
import app.mali.data.*
import app.mali.sms.*
import app.mali.ledger.Kind
import app.mali.money.*
import java.util.UUID
data class MappedBankEvent(val event:BankEvent,val parsed:BankResult.Candidate,val sender:BankSender,val account:Account){
 fun transferCandidate()=TransferCandidate(event.id,account.id,parsed.amount,parsed.income,parsed.reference,event.received)
}
data class BankPair(val debit:MappedBankEvent,val credit:MappedBankEvent)
class BankEngine(private val repo:JournalRepository,private val bank:BankRepository){
 companion object{
  fun mapping(s:Snapshot,sender:String,parsed:BankResult.Candidate):BankSender?{
   val all=s.senders.filter{BankParser.sender(it.address)==BankParser.sender(sender)}
   val exact=all.filter{it.suffix!=null&&it.suffix==parsed.suffix}
   val linked=(if(exact.isNotEmpty())exact else all.filter{it.suffix==null}).singleOrNull()?:return null
   return linked.takeIf{s.accounts.any{a->a.id==it.accountId&&a.currency==parsed.amount.currency.name}}
  }
  fun mapped(s:Snapshot,e:BankEvent):MappedBankEvent?{
   val p=e.body?.let(BankParser::parse) as? BankResult.Candidate?:return null
   val link=mapping(s,e.sender,p)?:return null
   val account=s.accounts.single{it.id==link.accountId}
   return MappedBankEvent(e,p,link,account)
  }
  fun pair(s:Snapshot,e:BankEvent):BankPair?{
   val a=mapped(s,e)?.takeIf{it.parsed.transfer&&it.event.status=="REVIEW"}?:return null
   val others=s.sms.filter{it.status=="REVIEW"}.mapNotNull{mapped(s,it)}.filter{it.parsed.transfer}
   val b=TransferMatch.unique(a.transferCandidate(),others.map{it.transferCandidate()})?:return null
   val match=others.single{it.event.id==b.id}
   val pair=if(a.parsed.income)BankPair(match,a)else BankPair(a,match)
   return pair.takeIf{it.credit.parsed.fee==null}
  }
  fun suggestedCategory(s:Snapshot,e:BankEvent,p:BankResult.Candidate?):String{
   val body=e.body?:return ""
   return s.templates.firstOrNull{it.id==BankParser.template(e.sender,body)}?.category
    ?:p?.let{candidate->candidate.merchant.takeIf{it.isNotBlank()}?.let{m->s.templates.firstOrNull{it.id==BankParser.merchantKey(e.sender,m,candidate.amount.currency)}?.category}}
    ?:CategoryClassifier.suggest(p?.merchant?.ifBlank{body}?:body,s.sms.asReversed().mapNotNull{old->
     if(old.sender!=e.sender||old.status!="POSTED")return@mapNotNull null
     val entry=s.activeEntries.firstOrNull{it.id==old.entryId&&it.kind in listOf("EXPENSE","INCOME")}?:return@mapNotNull null
     val oldBody=old.body?:return@mapNotNull null
     val oldParsed=BankParser.parse(oldBody) as? BankResult.Candidate
     CategoryExample(oldParsed?.merchant?.ifBlank{oldBody}?:oldBody,entry.category)
    })?.category.orEmpty()
  }
 }
 suspend fun accept(s:IncomingSms,allowAuto:Boolean=true){
  val snap=repo.snapshot()
  val sender=BankParser.sender(s.sender)
  if(snap.senders.none{BankParser.sender(it.address)==sender}||!BankParser.eligible(s.body))return
  val key=BankParser.eventId(s.sender,s.date,s.body)
  if(snap.sms.any{it.id==key})return
  val templateKey=BankParser.template(s.sender,s.body)
  if(snap.rules.any{it.id==templateKey}){bank.capture(BankEvent(key,sender,null,s.date,"IGNORED","rule"));return}
  val parsed=BankParser.parse(s.body)
  if(parsed==BankResult.Ignored)return
  val link=(parsed as? BankResult.Candidate)?.let{mapping(snap,sender,it)}
  val a=snap.accounts.singleOrNull{it.id==link?.accountId}
  val template=snap.templates.singleOrNull{it.id==templateKey&&it.sender==sender}
  val possibleDuplicate=snap.sms.any{old->
   old.sender==sender&&old.body?.let(BankParser::normalize)==BankParser.normalize(s.body)&&
    (kotlin.math.abs(old.received-s.date)<=120000L||!allowAuto||
     (java.time.Instant.ofEpochMilli(old.received).atZone(java.time.ZoneId.systemDefault()).toLocalTime()==java.time.LocalTime.MIDNIGHT&&
      java.time.Instant.ofEpochMilli(old.received).atZone(java.time.ZoneId.systemDefault()).toLocalDate()==java.time.Instant.ofEpochMilli(s.date).atZone(java.time.ZoneId.systemDefault()).toLocalDate()))
  }
  val reason=when{
   possibleDuplicate->"possible duplicate"
   parsed is BankResult.Review->parsed.reason
   parsed is BankResult.Candidate->when{
    a==null->"account"
    parsed.transfer->"transfer pair"
    parsed.refund->"refund"
    parsed.fee!=null->"fee review"
    parsed.reference==null->"reference missing"
    else->"confirm template"
   }
   else->"review"
  }
  val event=BankEvent(key,sender,s.body,s.date,reason=reason)
  if(!bank.capture(event))return
  if(allowAuto&&parsed is BankResult.Candidate&&parsed.transfer&&!possibleDuplicate){
   val updated=repo.snapshot()
   val pair=pair(updated,event)
   if(pair!=null&&pair.debit.account.currency==pair.credit.account.currency&&listOf(pair.debit,pair.credit).all{m->m.sender.auto&&m.event.reason!="possible duplicate"&&m.event.body?.let{b->updated.templates.any{it.id==BankParser.template(m.event.sender,b)&&it.auto}}==true}){
    confirmPair(pair,false)
   }
  }else if(allowAuto&&parsed is BankResult.Candidate&&a!=null&&link?.auto==true&&template?.auto==true&&reason=="confirm template"&&parsed.balance==null&&!parsed.refund){
   confirm(event,a,parsed.amount,parsed.income,parsed.merchant.ifBlank{"Bank transaction"},template.category,false)
  }
 }
 suspend fun confirm(e:BankEvent,a:Account,amount:Money,income:Boolean,title:String,category:String,learn:Boolean,opening:Boolean=false,externalTransfer:Boolean=false):Boolean{
  require(amount.currency.name==a.currency&&amount.minor>0)
  require(e.body?.let{!BankParser.isExceptional(it)&&!BankParser.sensitive(it)}==true)
  val p=e.body?.let(BankParser::parse) as? BankResult.Candidate
  require(p==null||p.amount.currency==amount.currency)
  require(p?.refund!=true&&(!externalTransfer&&p?.transfer!=true||externalTransfer&&p?.transfer==true&&p.amount==amount&&p.income==income))
  val matches=p!=null&&p.amount==amount&&p.income==income
  val ref=p?.reference?.let{BankParser.referenceId(e.sender,a.id,it)}
  val entry=Entry(UUID.randomUUID().toString(),a.id,null,if(income)Kind.INCOME.name else Kind.EXPENSE.name,a.currency,amount.minor,title.take(150),category.take(100),e.received,e.id)
  val fee=p?.fee?.takeIf{matches&&it.minor>0}?.let{Entry(UUID.randomUUID().toString(),a.id,null,Kind.EXPENSE.name,a.currency,it.minor,"Bank fee","Bank fees",e.received,e.id+":fee")}
  val templates=if(learn&&!externalTransfer&&matches&&e.body!=null){
   val body=checkNotNull(e.body);val first=BankTemplate(BankParser.template(e.sender,body),e.sender,category,true)
   val merchant=p?.merchant.orEmpty()
   listOf(first)+listOfNotNull(merchant.takeIf{it.isNotBlank()}?.let{BankTemplate(BankParser.merchantKey(e.sender,it,amount.currency),e.sender,category,false)})
  }else emptyList()
  val balance=p?.balance
  val suggested=if(opening&&matches&&balance!=null&&p?.fee==null){
   val signed=if(income)amount.minor else -amount.minor
   val initial=Math.subtractExact(balance.minor,signed)
   Entry(UUID.randomUUID().toString(),a.id,null,Kind.OPENING.name,a.currency,initial,"Opening balance from confirmed SMS","",e.received)
  }else null
  return bank.confirm(e.id,entry,fee,ref,templates,suggested,balance?.takeIf{matches}?.minor)
 }
 suspend fun confirmPair(pair:BankPair,learn:Boolean):Boolean{
  val s=repo.snapshot()
  val current=BankEngine.pair(s,pair.debit.event)?:return false
  require(current.credit.event.id==pair.credit.event.id)
  val d=current.debit;val c=current.credit
  val outRef=BankParser.referenceId(d.event.sender,d.account.id,checkNotNull(d.parsed.reference))
  val inRef=BankParser.referenceId(c.event.sender,c.account.id,checkNotNull(c.parsed.reference))
  val same=d.account.currency==c.account.currency
  val group=if(same)null else UUID.randomUUID().toString()
  val entries=mutableListOf(Entry(UUID.randomUUID().toString(),d.account.id,if(same)c.account.id else null,if(same)Kind.TRANSFER.name else Kind.FX_OUT.name,d.account.currency,d.parsed.amount.minor,"Internal bank transfer","",d.event.received,d.event.id,groupId=group))
  if(!same)entries.add(Entry(UUID.randomUUID().toString(),c.account.id,null,Kind.FX_IN.name,c.account.currency,c.parsed.amount.minor,"Internal bank transfer","",c.event.received,c.event.id,groupId=group))
  d.parsed.fee?.let{entries.add(Entry(UUID.randomUUID().toString(),d.account.id,null,Kind.EXPENSE.name,d.account.currency,it.minor,"Bank transfer fee","Bank fees",d.event.received,d.event.id+":fee",groupId=group))}
  val templates=if(learn)listOf(d,c).map{BankTemplate(BankParser.template(it.event.sender,checkNotNull(it.event.body)),it.event.sender,"",true)}else emptyList()
  return bank.confirmTransfer(d.event.id,c.event.id,entries,outRef,inRef,templates,d.parsed.balance?.minor,c.parsed.balance?.minor)
 }
 suspend fun confirmRefund(e:BankEvent,original:Entry,amount:Money):Boolean{
  val p=e.body?.let(BankParser::parse) as? BankResult.Candidate?:return false
  require(p.refund&&p.amount==amount&&original.currency==amount.currency.name&&mapping(repo.snapshot(),e.sender,p)?.accountId==original.accountId)
  val ref=p.reference?.let{BankParser.referenceId(e.sender,original.accountId,"refund:"+it)}
  return bank.confirmRefund(e.id,original.id,amount.minor,"Bank refund",ref,p.balance?.minor)
 }
}
