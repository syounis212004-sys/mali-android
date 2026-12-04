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
  fun mapping(s:Snapshot,sender:String,parsed:BankResult.Candidate,channel:String="SMS"):BankSender?{
   val all=s.senders.filter{it.enabled&&it.channel==channel&&BankParser.sender(it.address)==BankParser.sender(sender)}
   val exact=all.filter{it.suffix!=null&&it.suffix==parsed.suffix}
   val candidates=(if(exact.isNotEmpty())exact else all.filter{it.suffix==null})
   return candidates.filter{s.accounts.any{a->a.id==it.accountId&&a.currency==parsed.amount.currency.name}}.singleOrNull()
  }
  fun mapped(s:Snapshot,e:BankEvent):MappedBankEvent?{
   val p=e.body?.let{body->(BankParsing.parse(e.sender,body) as? BankResult.Candidate)?:if(e.status=="REVIEW"&&e.reason=="direction")VerifiedDirection.learn(s,e.sender,e.channel,body,e.received)else null}?:return null
   val link=mapping(s,e.sender,p,e.channel)?:return null
   val account=s.accounts.single{it.id==link.accountId}
   if(e.received<account.startAt)return null
   return MappedBankEvent(e,p,link,account)
  }
  fun pair(s:Snapshot,e:BankEvent):BankPair?{
   val a=mapped(s,e)?.takeIf{it.parsed.transfer&&it.event.status=="REVIEW"}?:return null
   val others=s.sms.filter{it.status=="REVIEW"}.mapNotNull{mapped(s,it)}.filter{it.parsed.transfer}
   val b=TransferMatch.unique(a.transferCandidate(),others.map{it.transferCandidate()})?:return null
   val match=others.single{it.event.id==b.id}
   val pair=if(a.parsed.income)BankPair(match,a)else BankPair(a,match)
   return pair
  }
  private fun debtLeg(entry:Entry,account:String,incoming:Boolean)=entry.kind=="TRANSFER"&&entry.personKey.isNotBlank()&&(if(incoming)entry.otherId==account&&entry.accountId.startsWith("person-debt:")else entry.accountId==account&&entry.otherId?.startsWith("person-debt:")==true)
  private fun matchingKinds(incoming:Boolean)=if(incoming)setOf("INCOME","UNCLASSIFIED_IN","INTERNAL_TRANSFER_IN","FX_IN","REFUND") else setOf("EXPENSE","UNCLASSIFIED_OUT","INTERNAL_TRANSFER_OUT","FX_OUT","TRANSFER")
  fun suggestedCategory(s:Snapshot,e:BankEvent,p:BankResult.Candidate?):String{
   val body=e.body?:return ""
   return s.templates.firstOrNull{it.id==BankParser.template(e.sender,body)}?.category
    ?:p?.let{candidate->candidate.merchant.takeIf{it.isNotBlank()}?.let{m->s.templates.firstOrNull{it.id==BankParser.merchantKey(e.sender,m,candidate.amount.currency)}?.category}}
    ?:CategoryClassifier.suggest(p?.merchant?.ifBlank{body}?:body,s.sms.asReversed().mapNotNull{old->
     if(old.sender!=e.sender||old.status!="POSTED")return@mapNotNull null
     val entry=s.activeEntries.firstOrNull{it.id==old.entryId&&it.kind in listOf("EXPENSE","INCOME")}?:return@mapNotNull null
     val oldBody=old.body?:return@mapNotNull null
     val oldParsed=BankParsing.parse(old.sender,oldBody) as? BankResult.Candidate
     CategoryExample(oldParsed?.merchant?.ifBlank{oldBody}?:oldBody,entry.category)
    })?.category.orEmpty()
  }
 }
 enum class AcceptOutcome{CAPTURED,DUPLICATE,IGNORED,UNAPPROVED}
 suspend fun accept(s:IncomingSms,allowAuto:Boolean=true):AcceptOutcome{
  val snap=repo.bankSnapshot()
  val sender=BankParser.sender(s.sender)
  if(snap.senders.none{it.enabled&&it.channel==s.channel&&BankParser.sender(it.address)==sender})return AcceptOutcome.UNAPPROVED
  if(!BankParser.eligible(s.body))return AcceptOutcome.IGNORED
  val key=if(s.channel=="SMS")BankParser.eventId(s.sender,s.date,s.body)else BankParser.eventId(s.sender,s.date,checkNotNull(s.deliveryKey))
  if(snap.sms.any{it.id==key})return AcceptOutcome.DUPLICATE
  val templateKey=BankParser.template(s.sender,s.body)
  if(snap.rules.any{it.id==templateKey}){bank.capture(BankEvent(key,sender,null,s.date,"IGNORED","rule",channel=s.channel,deliveryKey=s.deliveryKey));return AcceptOutcome.IGNORED}
  val builtIn=BankParsing.parse(sender,s.body)
  val parsed=if(allowAuto&&builtIn is BankResult.Review&&builtIn.reason=="direction")VerifiedDirection.learn(snap,sender,s.channel,s.body,s.date)?:builtIn else builtIn
  if(parsed==BankResult.Ignored)return AcceptOutcome.IGNORED
  if(BankParser.isExceptional(s.body)){
   bank.capture(BankEvent(key,sender,null,s.date,"IGNORED","not completed",channel=s.channel,deliveryKey=s.deliveryKey))
   return AcceptOutcome.IGNORED
  }
  val keys=bank.ensureDedupKeys()
  val digests=keys.associate{it.id to FinancialFingerprint.body(it.secret,sender,s.body)}
  val active=keys.first()
  val link=(parsed as? BankResult.Candidate)?.let{mapping(snap,sender,it,s.channel)}
  val a=snap.accounts.singleOrNull{it.id==link?.accountId}
  val candidate=parsed as? BankResult.Candidate
  if(a!=null&&s.date<a.startAt)return AcceptOutcome.IGNORED
  val statementRef=if(a!=null&&candidate?.reference!=null)BankParser.referenceId("ACCOUNT",a.id,checkNotNull(candidate.reference))else null
  fun sameDay(at:Long)=java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).toLocalDate()==java.time.Instant.ofEpochMilli(s.date).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
  val statementReferenceEntry=statementRef?.let{r->snap.entries.singleOrNull{it.source=="statement:"+r}}
  val statementMatch=statementReferenceEntry?.takeIf{entry->a!=null&&candidate!=null&&entry.deletedAt==null&&entry.accountId==a.id&&entry.currency==a.currency&&entry.minor==candidate.amount.minor&&entry.kind==(if(candidate.income)"UNCLASSIFIED_IN" else "UNCLASSIFIED_OUT")&&sameDay(entry.date)&&candidate.fee==null}
  val statementAmbiguity=statementReferenceEntry!=null||a!=null&&candidate!=null&&snap.entries.any{entry->
   entry.source?.startsWith("statement:")==true&&entry.currency==a.currency&&entry.minor==candidate.amount.minor&&(entry.accountId==a.id&&entry.kind in matchingKinds(candidate.income)||debtLeg(entry,a.id,candidate.income))&&sameDay(entry.date)
  }
  val refKeys=if(a!=null&&candidate?.reference!=null){val r=checkNotNull(candidate.reference);(snap.senders.filter{it.accountId==a.id}.map{BankParser.referenceId(it.address,a.id,r)}+BankParser.referenceId("ACCOUNT",a.id,r)+BankParser.referenceId(sender,a.id,r)).toSet()}else emptySet()
  // A known matching reference is resolved atomically by the repository. Similarity alone never merges records.
  val similarLedger=a!=null&&candidate!=null&&snap.entries.any{entry->
   val cashFee=if(entry.kind=="TRANSFER"&&entry.source!=null)snap.activeEntries.singleOrNull{it.relatedId==entry.id&&it.kind=="EXPENSE"&&it.source==entry.source+":fee"}else null
   val effectiveAmount=cashFee?.let{runCatching{Math.addExact(entry.minor,it.minor)}.getOrNull()}?:entry.minor
   if(entry.currency!=candidate.amount.currency.name||effectiveAmount!=candidate.amount.minor||!(entry.accountId==a.id&&entry.kind in matchingKinds(candidate.income)||debtLeg(entry,a.id,candidate.income))||kotlin.math.abs(entry.date-s.date)>600000L)return@any false
   val prior=snap.sms.firstOrNull{it.entryId==entry.id&&it.status=="POSTED"}
   prior?.referenceKey==null||refKeys.isEmpty()
  }
  val similarPending=a!=null&&candidate!=null&&snap.sms.any{old->
   if(old.status!="REVIEW"||kotlin.math.abs(old.received-s.date)>600000L)return@any false
   val prior=mapped(snap,old)?:return@any false
   prior.account.id==a.id&&prior.parsed.amount==candidate.amount&&prior.parsed.income==candidate.income&&
    (prior.parsed.reference==null||candidate.reference==null||prior.parsed.reference.equals(candidate.reference,true))
  }
  val possibleDuplicate=statementAmbiguity||similarLedger||similarPending||snap.sms.any{old->
   if(old.status=="POSTED"&&old.referenceKey in refKeys)return@any false
   if(old.status=="IGNORED")return@any false
   old.sender==sender&&(old.body?.let(BankParser::normalize)==BankParser.normalize(s.body)||(old.hmacKeyId!=null&&old.bodyHmac!=null&&digests[old.hmacKeyId]==old.bodyHmac))&&
    (kotlin.math.abs(old.received-s.date)<=120000L||!allowAuto||
     (java.time.Instant.ofEpochMilli(old.received).atZone(java.time.ZoneId.systemDefault()).toLocalTime()==java.time.LocalTime.MIDNIGHT&&
      java.time.Instant.ofEpochMilli(old.received).atZone(java.time.ZoneId.systemDefault()).toLocalDate()==java.time.Instant.ofEpochMilli(s.date).atZone(java.time.ZoneId.systemDefault()).toLocalDate()))
  }
  val blocked=snap.templates.any{it.id==templateKey&&it.blocked}
  val feeMode=if(candidate?.fee!=null&&a!=null&&!candidate.transfer&&!candidate.refund){
   val remembered=snap.templates.firstOrNull{it.id==feeKey(sender,a.id,candidate)}?.feeMode?.let{runCatching{FeeMode.valueOf(it)}.getOrNull()}
   val inferred=feeFromBalance(snap,a,candidate,s.date)
   if(remembered!=null&&inferred!=null&&remembered!=inferred)null else inferred?:remembered
  }else null
  val reason=when{
   blocked->"pattern paused"
   !allowAuto->"manual review"
   possibleDuplicate->"possible duplicate"
   parsed is BankResult.Review->parsed.reason
   parsed is BankResult.Candidate->when{
    a==null->"account"
    parsed.transfer->"transfer pair"
    parsed.refund->"refund"
    parsed.fee!=null->"fee review"
    parsed.reference==null->"ready"
    else->"ready"
   }
   else->"review"
  }
  val event=BankEvent(key,sender,s.body,s.date,reason=reason,channel=s.channel,deliveryKey=s.deliveryKey,bodyHmac=digests[active.id],hmacKeyId=active.id,patternKey=templateKey,merchantKey=candidate?.merchant?.takeIf{it.isNotBlank()}?.let{BankParser.merchantKey(sender,it,candidate.amount.currency)})
  if(!bank.capture(event))return AcceptOutcome.DUPLICATE
  if(allowAuto&&!blocked&&statementMatch!=null&&statementRef!=null){bank.linkStatementEvidence(event.id,statementMatch.id,statementRef,checkNotNull(a).id,checkNotNull(candidate).amount.minor,candidate.income);return AcceptOutcome.CAPTURED}
  if(allowAuto&&!blocked&&parsed is BankResult.Candidate&&parsed.transfer&&!possibleDuplicate){
   val updated=repo.bankSnapshot()
   val pair=pair(updated,event)
   if(pair!=null&&listOf(pair.debit,pair.credit).all{m->m.sender.auto&&m.event.reason !in setOf("possible duplicate","pattern paused","manual review")&&m.parsed.fee==null}){
    confirmPair(pair,false)
   }else if(pair==null&&a!=null&&AutoDecisionPolicy.canPostUnclassifiedTransfer(parsed,link?.auto==true,possibleDuplicate,s.channel=="SMS"||s.channel=="NOTIFICATION"&&!s.deliveryKey.isNullOrBlank())){
    if(confirm(event,a,parsed.amount,parsed.income,parsed.merchant.ifBlank{"Bank transfer"},"",false,externalTransfer=true))linkPostedSameCurrency(event.id)
   }
  }else if(allowAuto&&!blocked&&parsed is BankResult.Candidate&&a!=null&&link?.auto==true&&!possibleDuplicate&&parsed.refund&&parsed.fee==null&&parsed.originalReference!=null&&parsed.reference!=null){
   val originalRef=checkNotNull(parsed.originalReference)
   val keys=snap.senders.filter{it.accountId==a.id}.map{BankParser.referenceId(it.address,a.id,originalRef)}+BankParser.referenceId("ACCOUNT",a.id,originalRef)
   val originals=snap.sms.filter{it.status=="POSTED"&&it.referenceKey in keys}.mapNotNull{it.entryId}.distinct()
   val original=snap.activeEntries.singleOrNull{it.id in originals&&it.kind=="EXPENSE"&&it.accountId==a.id&&it.currency==a.currency}
   if(original!=null&&original.groupId==null){
    val used=snap.activeEntries.filter{it.kind=="REFUND"&&it.relatedId==original.id}.fold(java.math.BigInteger.ZERO){sum,r->sum+java.math.BigInteger.valueOf(r.minor)}
    if(used+java.math.BigInteger.valueOf(parsed.amount.minor)<=java.math.BigInteger.valueOf(original.minor))confirmRefund(event,original,parsed.amount)
   }
  }else if(allowAuto&&!blocked&&parsed is BankResult.Candidate&&a!=null&&AutoDecisionPolicy.canPostClear(if(feeMode!=null)parsed.copy(fee=null)else parsed,link?.auto==true,possibleDuplicate,s.channel=="SMS"||s.channel=="NOTIFICATION"&&!s.deliveryKey.isNullOrBlank())){
   confirm(event,a,parsed.amount,parsed.income,parsed.merchant.ifBlank{"Bank transaction"},suggestedCategory(snap,event,parsed),false,feeMode=feeMode)
  }
  return AcceptOutcome.CAPTURED
 }
 /** Reclassify two already-posted same-currency legs without moving money again. */
 private suspend fun linkPostedSameCurrency(eventId:String){
  val snap=repo.bankSnapshot()
  val eligible=snap.sms.filter{it.status=="POSTED"&&it.reason in setOf("","balance mismatch")}.mapNotNull{e->
   val m=mapped(snap,e)?:return@mapNotNull null
   val entry=snap.activeEntries.singleOrNull{it.id==e.entryId}?:return@mapNotNull null
   m.takeIf{m.parsed.transfer&&m.parsed.fee==null&&entry.kind==(if(m.parsed.income)"UNCLASSIFIED_IN" else "UNCLASSIFIED_OUT")&&entry.category.isBlank()&&entry.minor==m.parsed.amount.minor}
  }
  val a=eligible.singleOrNull{it.event.id==eventId}?:return
  val same=eligible.filter{it.parsed.amount.currency==a.parsed.amount.currency}
  val b=TransferMatch.unique(a.transferCandidate(),same.map{it.transferCandidate()})?:return
  val other=same.single{it.event.id==b.id}
  val debit=if(a.parsed.income)other else a
  val credit=if(a.parsed.income)a else other
  bank.linkPostedTransfer(debit.event.id,credit.event.id)
 }
 private fun feeKey(sender:String,accountId:String,p:BankResult.Candidate)=BankParser.eventId(sender,0,"fee:"+accountId+":"+p.amount.currency.name+":"+p.income+":"+p.transfer+":"+p.refund)
 private fun feeFromBalance(s:Snapshot,a:Account,p:BankResult.Candidate,at:Long):FeeMode?{
  val reported=p.balance?:return null;val fee=p.fee?:return null
  val anchor=s.sms.asSequence().filter{it.status=="POSTED"&&it.reason.isEmpty()&&it.received<at}.sortedByDescending{it.received}.mapNotNull{e->
   val m=mapped(s,e)?:return@mapNotNull null
   if(m.account.id==a.id&&m.parsed.balance!=null)m else null
  }.firstOrNull()?:return null
  if(s.activeEntries.any{(it.accountId==a.id||it.otherId==a.id)&&it.date>anchor.event.received&&it.date<=at})return null
  val before=app.mali.ledger.Ledger.balance(a.id,Currency.valueOf(a.currency),s.activeEntries.filter{it.date<=anchor.event.received}.map{it.journal()}).minor
  if(before!=anchor.parsed.balance?.minor)return null
  return FeeSemantics.infer(before,p.amount.minor,fee.minor,reported.minor,p.income)
 }
 /** Re-evaluate a previously unmapped event after an explicit source/account binding. */
 suspend fun retryMapped(e:BankEvent,allowLearned:Boolean=false):Boolean{
  val snap=repo.bankSnapshot()
  val event=snap.sms.singleOrNull{it.id==e.id&&it.status=="REVIEW"&&(it.reason=="account"||allowLearned&&it.reason in setOf("direction","ready"))}?:return false
  val m=mapped(snap,event)?:return false
  val p=m.parsed
  if(allowLearned&&event.reason in setOf("direction","ready")&&(p.reference.isNullOrBlank()||event.reason=="direction"&&event.body?.let(BankParser::parse) !is BankResult.Review))return false
  if(!m.sender.auto||p.refund||p.fee!=null||snap.templates.any{it.id==event.patternKey&&it.blocked})return false
  val statementConflict=snap.entries.any{it.source?.startsWith("statement:")==true&&it.accountId==m.account.id&&(it.source=="statement:"+p.reference?.let{ref->BankParser.referenceId("ACCOUNT",m.account.id,ref)}||it.currency==m.account.currency&&it.minor==p.amount.minor&&it.kind in matchingKinds(p.income)&&Planning.day(it)==java.time.Instant.ofEpochMilli(event.received).atZone(java.time.ZoneId.systemDefault()).toLocalDate())}
  val ambiguous=statementConflict||snap.entries.any{entry->entry.currency==p.amount.currency.name&&entry.minor==p.amount.minor&&(entry.accountId==m.account.id&&entry.kind in matchingKinds(p.income)||debtLeg(entry,m.account.id,p.income))&&kotlin.math.abs(entry.date-event.received)<=600000L&&(p.reference==null||snap.sms.none{it.entryId==entry.id&&it.status=="POSTED"&&it.referenceKey!=null})}||
   snap.sms.any{other->other.id!=event.id&&other.status=="REVIEW"&&kotlin.math.abs(other.received-event.received)<=600000L&&mapped(snap,other)?.let{it.account.id==m.account.id&&it.parsed.amount==p.amount&&it.parsed.income==p.income&&(p.reference==null||it.parsed.reference==null)}==true}
  if(ambiguous)return false
  val posted=confirm(event,m.account,p.amount,p.income,p.merchant.ifBlank{"Bank transaction"},if(p.transfer)"" else suggestedCategory(snap,event,p),false,externalTransfer=p.transfer)
  if(posted&&p.transfer)linkPostedSameCurrency(event.id)
  return posted
 }
 suspend fun confirm(e:BankEvent,a:Account,amount:Money,income:Boolean,title:String,category:String,learn:Boolean,opening:Boolean=false,externalTransfer:Boolean=false,feeMode:FeeMode?=null,rememberFee:Boolean=false):Boolean{
  require(amount.currency.name==a.currency&&amount.minor>0)
  require(e.body?.let{!BankParser.isExceptional(it)&&!BankParser.sensitive(it)}==true)
  val before=repo.bankSnapshot()
  val p=e.body?.let{body->(BankParsing.parse(e.sender,body) as? BankResult.Candidate)?:VerifiedDirection.candidate(body,income)?.takeIf{it.amount==amount&&mapping(before,e.sender,it,e.channel)?.accountId==a.id&&VerifiedDirection.proves(before,a,e.received,it)}}
  require(p==null||p.amount.currency==amount.currency)
  require(p?.refund!=true&&(!externalTransfer&&p?.transfer!=true||externalTransfer&&p?.transfer==true&&p.amount==amount&&p.income==income))
  val matches=p!=null&&p.amount==amount&&p.income==income
  val ref=p?.reference?.let{BankParser.referenceId("ACCOUNT",a.id,it)}
  val refAliases=p?.reference?.let{r->(repo.bankSnapshot().senders.filter{it.accountId==a.id}.map{BankParser.referenceId(it.address,a.id,r)}+BankParser.referenceId(e.sender,a.id,r)).toSet()}.orEmpty()
  val parsedFee=p?.fee
  require(parsedFee==null||matches&&feeMode!=null){"Fee semantics require explicit confirmation"}
  val principal=if(parsedFee!=null)FeeSemantics.principal(amount.minor,parsedFee.minor,income,checkNotNull(feeMode)) else amount.minor
  val person=if(externalTransfer&&p?.merchant?.isNotBlank()==true)PersonIdentity.display(p.merchant)else ""
  val entry=Entry(UUID.randomUUID().toString(),a.id,null,if(externalTransfer){if(income)Kind.UNCLASSIFIED_IN.name else Kind.UNCLASSIFIED_OUT.name}else if(income)Kind.INCOME.name else Kind.EXPENSE.name,a.currency,principal,title.take(150),category.take(100),e.received,e.id,personKey=if(person.isBlank())""else PersonIdentity.key(person),personName=person)
  val fee=p?.fee?.takeIf{matches&&it.minor>0}?.let{Entry(UUID.randomUUID().toString(),a.id,null,Kind.EXPENSE.name,a.currency,it.minor,"Bank fee","Bank fees",e.received,e.id+":fee")}
  val verifiedCategory=matches&&category.isNotBlank()&&p?.reference!=null&&mapping(repo.bankSnapshot(),e.sender,p,e.channel)?.auto==true
  val templates=if((learn||verifiedCategory)&&!externalTransfer&&matches&&e.body!=null){
   val body=checkNotNull(e.body);val first=BankTemplate(BankParser.template(e.sender,body),e.sender,category,false)
   val merchant=p?.merchant.orEmpty()
   listOf(first)+listOfNotNull(merchant.takeIf{it.isNotBlank()}?.let{BankTemplate(BankParser.merchantKey(e.sender,it,amount.currency),e.sender,category,false)})
  }else emptyList()
  val feeRule=if(rememberFee&&matches&&p?.fee!=null&&feeMode!=null)listOf(BankTemplate(feeKey(e.sender,a.id,p),e.sender,"",false,feeMode=feeMode.name))else emptyList()
  val balance=p?.balance
  val suggested=if(opening&&matches&&balance!=null&&p?.fee==null){
   val signed=if(income)amount.minor else -amount.minor
   val initial=Math.subtractExact(balance.minor,signed)
   Entry(UUID.randomUUID().toString(),a.id,null,Kind.OPENING.name,a.currency,initial,"Opening balance from confirmed SMS","",e.received)
  }else null
  return bank.confirm(e.id,entry,fee,ref,templates+feeRule,suggested,balance?.takeIf{matches}?.minor,refAliases)
 }
 suspend fun confirmPair(pair:BankPair,learn:Boolean,debitMode:FeeMode?=null,creditMode:FeeMode?=null):Boolean{
  val s=repo.snapshot()
  val current=BankEngine.pair(s,pair.debit.event)?:return false
  require(current.credit.event.id==pair.credit.event.id)
  val d=current.debit;val c=current.credit
  val outRef=BankParser.referenceId(d.event.sender,d.account.id,checkNotNull(d.parsed.reference))
  val inRef=BankParser.referenceId(c.event.sender,c.account.id,checkNotNull(c.parsed.reference))
  val debitPrincipal=d.parsed.fee?.let{FeeSemantics.principal(d.parsed.amount.minor,it.minor,false,checkNotNull(debitMode))}?:d.parsed.amount.minor
  val creditPrincipal=c.parsed.fee?.let{FeeSemantics.principal(c.parsed.amount.minor,it.minor,true,checkNotNull(creditMode))}?:c.parsed.amount.minor
  val same=d.account.currency==c.account.currency
  require(!same||debitPrincipal==creditPrincipal){"Transfer principals do not match"}
  val group=if(same)null else UUID.randomUUID().toString()
  val entries=mutableListOf(Entry(UUID.randomUUID().toString(),d.account.id,if(same)c.account.id else null,if(same)Kind.TRANSFER.name else Kind.FX_OUT.name,d.account.currency,debitPrincipal,"Internal bank transfer","",d.event.received,d.event.id,groupId=group))
  if(!same)entries.add(Entry(UUID.randomUUID().toString(),c.account.id,null,Kind.FX_IN.name,c.account.currency,creditPrincipal,"Internal bank transfer","",c.event.received,c.event.id,groupId=group))
  d.parsed.fee?.let{entries.add(Entry(UUID.randomUUID().toString(),d.account.id,null,Kind.EXPENSE.name,d.account.currency,it.minor,"Bank transfer fee","Bank fees",d.event.received,d.event.id+":fee",groupId=group))}
  c.parsed.fee?.let{entries.add(Entry(UUID.randomUUID().toString(),c.account.id,null,Kind.EXPENSE.name,c.account.currency,it.minor,"Bank transfer fee","Bank fees",c.event.received,c.event.id+":fee",groupId=group))}
  val templates=if(learn)listOf(d,c).map{BankTemplate(BankParser.template(it.event.sender,checkNotNull(it.event.body)),it.event.sender,"",true)}else emptyList()
  return bank.confirmTransfer(d.event.id,c.event.id,entries,outRef,inRef,templates,d.parsed.balance?.minor,c.parsed.balance?.minor)
 }
 suspend fun confirmRefund(e:BankEvent,original:Entry,amount:Money):Boolean{
  val p=e.body?.let{BankParsing.parse(e.sender,it)} as? BankResult.Candidate?:return false
  require(p.refund&&p.amount==amount&&original.currency==amount.currency.name&&mapping(repo.bankSnapshot(),e.sender,p,e.channel)?.accountId==original.accountId)
  val ref=p.reference?.let{BankParser.referenceId("ACCOUNT",original.accountId,"refund:"+it)}
  return bank.confirmRefund(e.id,original.id,amount.minor,"Bank refund",ref,p.balance?.minor,original.accountId,amount.currency.name)
 }
}
