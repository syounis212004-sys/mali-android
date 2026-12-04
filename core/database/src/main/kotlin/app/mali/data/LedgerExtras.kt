package app.mali.data
import androidx.room.*
import app.mali.money.*
import app.mali.ledger.Kind
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.time.LocalDate
import java.util.UUID
import org.json.JSONObject
@Entity(tableName="finance_categories")
data class FinanceCategory(@PrimaryKey val id:String,val name:String,val parentId:String?,@ColumnInfo(defaultValue="''") val color:String="")
@Entity(tableName="fx_quotes")
data class FxQuote(@PrimaryKey val id:String,val base:String,val counter:String,val day:String,val rate:String)
@Entity(tableName="quick_entries")
data class QuickEntry(@PrimaryKey val id:String,val name:String,val accountId:String,val kind:String,val minor:Long,val category:String)
@Entity(tableName="expense_splits",indices=[Index("entryId")])
data class ExpenseSplit(@PrimaryKey val id:String,val entryId:String,val category:String,val minor:Long)
@Entity(tableName="entry_revisions",indices=[Index("entryId")])
data class EntryRevision(@PrimaryKey val id:String,val entryId:String,val previous:String,val date:Long,val action:String)
object EntryJson{
 fun encode(e:Entry)=JSONObject().put("id",e.id).put("account",e.accountId).put("other",e.otherId?:JSONObject.NULL).put("kind",e.kind).put("currency",e.currency).put("minor",e.minor.toString()).put("title",e.title).put("category",e.category).put("date",e.date.toString()).put("source",e.source?:JSONObject.NULL).put("group",e.groupId?:JSONObject.NULL).put("related",e.relatedId?:JSONObject.NULL).put("deleted",e.deletedAt?.toString()?:JSONObject.NULL).put("notes",e.notes).put("personKey",e.personKey).put("personName",e.personName)
 private fun opt(o:JSONObject,k:String)=if(o.isNull(k))null else o.getString(k)
 fun decode(o:JSONObject)=Entry(o.getString("id"),o.getString("account"),opt(o,"other"),o.getString("kind"),o.getString("currency"),o.getString("minor").toLong(),o.getString("title"),o.getString("category"),o.getString("date").toLong(),opt(o,"source"),opt(o,"group"),opt(o,"related"),opt(o,"deleted")?.toLong(),o.optString("notes",""),o.optString("personKey",""),o.optString("personName",""))
}
data class StatementCorrection(val entryId:String,val oldMinor:Long,val newMinor:Long,val referenceKey:String)
class LedgerExtras(private val db:MaliDatabase){
 private val dao=db.dao()
 private val repo=JournalRepository(db)
 private fun id()=UUID.randomUUID().toString()
 suspend fun transfer(from:Account,to:Account,amount:Money,received:Money,fee:Money?,title:String)=db.withTransaction{
  require(from.id!=to.id&&from.currency!=to.currency&&amount.currency.name==from.currency&&received.currency.name==to.currency&&amount.minor>0&&received.minor>0)
  require(fee==null||(fee.currency==amount.currency&&fee.minor>0))
  val group=id();val now=System.currentTimeMillis()
  check(repo.post(Entry(id(),from.id,null,Kind.FX_OUT.name,from.currency,amount.minor,title,"",now,groupId=group)))
  check(repo.post(Entry(id(),to.id,null,Kind.FX_IN.name,to.currency,received.minor,title,"",now,groupId=group)))
  if(fee!=null)check(repo.post(Entry(id(),from.id,null,Kind.EXPENSE.name,from.currency,fee.minor,"Transfer fee","Bank fees",now,groupId=group)))
 }
 /** Record a confirmed cash exchange, optionally reusing a previously captured debit. */
 suspend fun recordCashExchange(fromId:String,cashId:String,debited:Money,received:Money,existingId:String?=null)=db.withTransaction{
  val s=repo.snapshot()
  val from=s.accounts.single{it.id==fromId};val cash=s.accounts.single{it.id==cashId}
  require(from.id!=cash.id&&from.type in setOf("BANK","WALLET")&&cash.type=="CASH"&&from.currency==cash.currency&&debited.currency.name==from.currency&&received.currency==debited.currency&&received.minor in 1..debited.minor)
  val now=System.currentTimeMillis()
  val fee=Math.subtractExact(debited.minor,received.minor)
  val old=existingId?.let{id->s.activeEntries.single{it.id==id}}
  if(old!=null){
   require(old.kind=="UNCLASSIFIED_OUT"&&old.accountId==from.id&&old.currency==from.currency&&old.minor==debited.minor&&old.category.isBlank()&&old.groupId==null&&old.relatedId==null&&old.source!=null&&s.entries.none{it.source==old.source+":fee"||it.relatedId==old.id}&&s.revisions.none{it.entryId==old.id})
  }else{
   require(s.activeEntries.none{it.accountId==from.id&&it.currency==from.currency&&it.kind=="UNCLASSIFIED_OUT"&&it.minor==debited.minor&&kotlin.math.abs(now-it.date)<=86400000L}){"Choose the existing debit instead"}
  }
  val source=old?.source?:"cash-exchange:"+id()
  val transfer=if(old==null)Entry(id(),from.id,cash.id,"TRANSFER",from.currency,received.minor,"Cash withdrawal","",now,source) else old.copy(otherId=cash.id,kind="TRANSFER",minor=received.minor,title="Cash withdrawal",category="")
  val feeEntry=if(fee>0L)Entry(id(),from.id,null,"EXPENSE",from.currency,fee,"Cash withdrawal fee","Bank fees",transfer.date,source+":fee",relatedId=transfer.id)else null
  val next=s.entries.filter{it.id!=transfer.id}+listOfNotNull(transfer,feeEntry)
  JournalRepository.validateSnapshot(s.copy(entries=next))
  if(old!=null){
   dao.insertRevision(EntryRevision(id(),old.id,EntryJson.encode(old).toString(),now,"CASH_EXCHANGE"))
   dao.updateEntry(transfer)
  }else dao.insertEntry(transfer)
  if(feeEntry!=null)dao.insertEntry(feeEntry)
 }
 /** A user-confirmed balance difference is not income or expense. Recheck the preview before committing. */
 suspend fun settleBalance(accountId:String,expected:Money,actual:Money):Boolean=db.withTransaction{
  val s=repo.snapshot();val a=s.accounts.single{it.id==accountId}
  require(expected.currency==actual.currency&&actual.currency.name==a.currency)
  require(s.balance(a)==expected){"Balance changed; reopen the preview"}
  val delta=Math.subtractExact(actual.minor,expected.minor)
  if(delta==0L)return@withTransaction false
  val now=System.currentTimeMillis()
  check(repo.post(Entry(id(),a.id,null,Kind.BALANCE_ADJUSTMENT.name,a.currency,delta,"Balance adjustment","",now,notes="Previous: "+expected.minor+"; confirmed: "+actual.minor)))
  true
 }
 /** Apply an explicitly previewed import only against the unchanged encrypted ledger. */
 suspend fun applyStatement(expected:Snapshot,entries:List<Entry>,corrections:List<StatementCorrection> = emptyList())=db.withTransaction{
  val current=repo.snapshot()
  require(current==expected){"Ledger changed; reopen statement preview"}
  require(entries.size+corrections.size<=50000&&entries.all{it.kind in setOf("UNCLASSIFIED_IN","UNCLASSIFIED_OUT")&&it.source?.startsWith("statement:")==true})
  require(corrections.map{it.entryId}.distinct().size==corrections.size)
  val updated=corrections.associate{c->
   require(c.referenceKey.matches(Regex("[a-f0-9]{64}"))&&c.newMinor>0L&&c.newMinor!=c.oldMinor)
   val e=current.activeEntries.single{it.id==c.entryId}
   require(e.minor==c.oldMinor&&e.kind in setOf("UNCLASSIFIED_IN","UNCLASSIFIED_OUT")&&e.groupId==null&&e.relatedId==null&&e.personKey.isBlank()&&current.entries.none{it.relatedId==e.id||e.source!=null&&it.source==e.source+":fee"}&&current.splits.none{it.entryId==e.id}&&current.planPayments.none{it.entryId==e.id})
   require(current.activeEntries.none{it.accountId==e.accountId&&it.kind=="BALANCE_ADJUSTMENT"&&it.date>=e.date})
   require(e.source=="statement:"+c.referenceKey||current.sms.any{it.entryId==e.id&&it.referenceKey==c.referenceKey&&it.status in setOf("POSTED","DUPLICATE")})
   e.id to e.copy(minor=c.newMinor)
  }
  val now=System.currentTimeMillis()
  val revisions=corrections.map{c->val e=current.activeEntries.single{it.id==c.entryId};EntryRevision(id(),e.id,EntryJson.encode(e).toString(),now,"STATEMENT_CORRECTION")}
  JournalRepository.validateSnapshot(current.copy(entries=current.entries.map{updated[it.id]?:it}+entries,revisions=current.revisions+revisions))
  entries.forEach{dao.insertEntry(it)}
  updated.values.forEach{dao.updateEntry(it)}
  revisions.forEach{dao.insertRevision(it)}
  current.sms.filter{it.entryId in updated.keys&&it.status=="POSTED"}.forEach{dao.updateSms(it.copy(reason="statement corrected"))}
 }
 /** Group by a verified or explicitly selected name; a split assigns a distinct durable identity. */
 suspend fun assignPerson(entryId:String,name:String,separate:Boolean=false,existingKey:String?=null)=db.withTransaction{
  val s=repo.snapshot();val e=s.activeEntries.single{it.id==entryId}
  require(e.kind in setOf("UNCLASSIFIED_OUT","UNCLASSIFIED_IN"))
  val display=PersonIdentity.display(name)
  val key=if(display.isEmpty())"" else if(existingKey!=null){require(s.activeEntries.any{it.personKey==existingKey});existingKey}else if(separate)PersonIdentity.separate(display,id())else PersonIdentity.key(display)
  revise(e,e.copy(personKey=key,personName=display),"PERSON_ASSIGNMENT",s)
 }
 /** Two debt accounts preserve gross receivables and payables independently. */
 suspend fun personDebt(name:String,key:String,accountId:String,amount:Money,operation:String,existingId:String?=null)=db.withTransaction{
  val display=PersonIdentity.display(name);require(display.isNotEmpty()&&key.matches(Regex("[a-f0-9]{64}"))&&amount.minor>0)
  val s=repo.snapshot();val a=s.accounts.single{it.id==accountId}
  require(a.type!="DEBT"&&a.currency==amount.currency.name)
  require(operation in setOf("LEND","BORROW","COLLECT","REPAY"))
  val outgoing=operation in setOf("LEND","REPAY")
  val expectedKind=if(outgoing)"UNCLASSIFIED_OUT" else "UNCLASSIFIED_IN"
  val existing=existingId?.let{s.activeEntries.single{e->e.id==it}}
  if(existing!=null){
   require(existing.kind==expectedKind&&existing.accountId==a.id&&existing.currency==a.currency&&existing.minor==amount.minor&&existing.groupId==null&&existing.relatedId==null&&(existing.personKey.isBlank()||existing.personKey==key)&&s.entries.none{it.relatedId==existing.id||existing.source!=null&&it.source==existing.source+":fee"}&&s.splits.none{it.entryId==existing.id}&&s.planPayments.none{it.entryId==existing.id})
  }else{
   require(s.activeEntries.none{it.kind==expectedKind&&it.accountId==a.id&&it.minor==amount.minor&&it.currency==a.currency&&(it.personKey.isBlank()||it.personKey==key)&&kotlin.math.abs(System.currentTimeMillis()-it.date)<=86400000L}){"Select the existing bank movement to avoid double posting"}
  }
  val receivable=operation in setOf("LEND","COLLECT")
  val debtId=PersonIdentity.debtAccount(key,a.currency,receivable)
  val d=s.accounts.singleOrNull{it.id==debtId}?:Account(debtId,display,a.currency,"DEBT").also{require(operation in setOf("LEND","BORROW"));repo.addAccount(it,null)}
  require(d.type=="DEBT"&&d.currency==a.currency)
  val owed=s.balance(d).minor
  if(operation=="COLLECT")require(owed>=amount.minor)
  if(operation=="REPAY")require(owed<=-amount.minor)
  val from=if(operation in setOf("LEND","REPAY"))a else d
  val to=if(from==a)d else a
  if(existing==null)check(repo.post(Entry(id(),from.id,to.id,"TRANSFER",a.currency,amount.minor,display,"",System.currentTimeMillis(),personKey=key,personName=display)))
  else revise(existing,existing.copy(accountId=from.id,otherId=to.id,kind="TRANSFER",category="",personKey=key,personName=display),"PERSON_DEBT_LINK",repo.snapshot())
 }
 suspend fun classifyUnclassified(entryId:String,category:String)=db.withTransaction{
  val s=repo.snapshot();val e=s.activeEntries.single{it.id==entryId}
  require(e.kind in setOf("UNCLASSIFIED_IN","UNCLASSIFIED_OUT")&&e.groupId==null&&e.relatedId==null&&category.trim().length in 1..100)
  revise(e,e.copy(kind=if(e.kind=="UNCLASSIFIED_IN")"INCOME" else "EXPENSE",category=category.trim()),"CLASSIFY",s)
 }
 suspend fun refund(originalId:String,amount:Money,title:String)=db.withTransaction{
  val s=repo.snapshot();val original=s.activeEntries.single{it.id==originalId}
  require(original.kind==Kind.EXPENSE.name&&original.groupId==null&&original.currency==amount.currency.name&&amount.minor>0&&s.splits.none{it.entryId==originalId})
  val used=s.activeEntries.filter{it.kind==Kind.REFUND.name&&it.relatedId==originalId}.fold(BigInteger.ZERO){a,e->a+BigInteger.valueOf(e.minor)}
  require(used+BigInteger.valueOf(amount.minor)<=BigInteger.valueOf(original.minor))
  check(repo.post(Entry(id(),original.accountId,null,Kind.REFUND.name,original.currency,amount.minor,title,original.category,System.currentTimeMillis(),relatedId=originalId)))
 }
 suspend fun category(name:String,parent:String?,color:String="")=db.withTransaction{
  val s=repo.snapshot();require(name.trim().length in 1..100&&(parent==null||s.categories.any{it.id==parent&&it.parentId==null}))
  require(s.categories.none{it.name.equals(name.trim(),true)&&it.parentId==parent})
  require(color.isEmpty()||color.matches(Regex("#[0-9A-Fa-f]{6}")));dao.putCategory(FinanceCategory(id(),name.trim(),parent,color))
 }
 suspend fun categoryColor(id:String,color:String)=db.withTransaction{
  require(color.isEmpty()||color.matches(Regex("#[0-9A-Fa-f]{6}")))
  val c=dao.categories().single{it.id==id};dao.putCategory(c.copy(color=color))
 }
 suspend fun rate(base:Currency,counter:Currency,day:String,value:String)=db.withTransaction{
  val quote=FxQuote(base.name+":"+counter.name+":"+day,base.name,counter.name,day,value)
  validateRate(quote);dao.putRate(quote)
 }
 suspend fun quick(name:String,a:Account,kind:Kind,amount:Money,category:String)=db.withTransaction{
  require(name.length in 1..100&&kind in setOf(Kind.INCOME,Kind.EXPENSE)&&amount.minor>0&&amount.currency.name==a.currency)
  require(dao.accounts().any{it.id==a.id});dao.putQuick(QuickEntry(id(),name,a.id,kind.name,amount.minor,category.take(100)))
 }
 suspend fun useQuick(q:QuickEntry)=db.withTransaction{
  val a=dao.accounts().single{it.id==q.accountId};check(repo.post(Entry(id(),a.id,null,q.kind,a.currency,q.minor,q.name,q.category,System.currentTimeMillis())))
 }
 suspend fun split(entryId:String,parts:List<Pair<String,Long>>)=db.withTransaction{
  val s=repo.snapshot();val e=s.activeEntries.single{it.id==entryId}
  require(e.kind==Kind.EXPENSE.name&&s.activeEntries.none{it.relatedId==e.id}&&parts.size in 2..20&&parts.all{it.first.length in 1..100&&it.second>0})
  require(parts.fold(BigInteger.ZERO){a,p->a+BigInteger.valueOf(p.second)}==BigInteger.valueOf(e.minor))
  dao.clearEntrySplits(entryId);parts.forEach{dao.insertSplit(ExpenseSplit(id(),entryId,it.first,it.second))}
 }
 private fun editable(s:Snapshot,e:Entry){require(canTrash(s,e)){"Linked transactions cannot be deleted separately"}}
 private suspend fun redactEntryReference(e:Entry,s:Snapshot){
  s.sms.filter{it.entryId==e.id}.forEach{dao.updateSms(it.copy(entryId=null,body=null,reason="deleted"))}
  dao.clearEntryReceipts(e.id);dao.clearEntrySplits(e.id);dao.clearEntryRevisions(e.id);dao.deleteEntry(e.id)
 }
 private suspend fun revise(old:Entry,new:Entry,action:String,s:Snapshot){
  JournalRepository.validateEntry(new,s.accounts)
  JournalRepository.validateSnapshot(s.copy(entries=s.entries.map{if(it.id==new.id)new else it}))
  dao.insertRevision(EntryRevision(id(),old.id,EntryJson.encode(old).toString(),System.currentTimeMillis(),action));dao.updateEntry(new)
 }
 suspend fun edit(entryId:String,title:String,minor:Long,category:String,notes:String)=db.withTransaction{
  val s=repo.snapshot();val e=s.activeEntries.single{it.id==entryId};require(minor==e.minor||canChangeAmount(s,e));require(title.isNotBlank()&&title.length<=150&&category.length<=100&&notes.length<=1000)
  revise(e,e.copy(title=title,minor=minor,category=category,notes=notes),"EDIT",s)
  s.sms.filter{it.entryId==e.id}.forEach{event->
   dao.updateSms(event.copy(reason="corrected"))
   if(minor!=e.minor){
    event.patternKey?.let{key->val prior=s.templates.firstOrNull{it.id==key};dao.putTemplate(BankTemplate(key,event.sender,prior?.category.orEmpty(),false,true))}
    s.templates.filter{it.sender==event.sender&&it.auto}.forEach{dao.putTemplate(it.copy(auto=false))}
   }
   if(category!=e.category&&category.isNotBlank())event.merchantKey?.let{key->dao.putTemplate(BankTemplate(key,event.sender,category,false))}
  }
 }
 suspend fun trash(entryId:String)=db.withTransaction{val s=repo.snapshot();val e=s.activeEntries.single{it.id==entryId};editable(s,e);revise(e,e.copy(deletedAt=System.currentTimeMillis()),"TRASH",s)}
 suspend fun restore(entryId:String)=db.withTransaction{val s=repo.snapshot();val e=s.entries.single{it.id==entryId};require(e.deletedAt!=null);editable(s,e);revise(e,e.copy(deletedAt=null),"RESTORE",s)}
 suspend fun undo(entryId:String)=db.withTransaction{
  val s=repo.snapshot();val e=s.entries.single{it.id==entryId}
  val rev=s.revisions.filter{it.entryId==entryId}.maxByOrNull{it.date}?:error("No revision")
  val before=EntryJson.decode(JSONObject(rev.previous));require(before.id==entryId&&(before.minor==e.minor||canChangeAmount(s,e))&&(before.deletedAt==e.deletedAt||canTrash(s,e)));revise(e,before,"UNDO",s)
 }
 suspend fun erase(entryId:String)=db.withTransaction{val s=repo.snapshot();val e=s.entries.single{it.id==entryId};require(e.deletedAt!=null);editable(s,e);redactEntryReference(e,s)}
 suspend fun purgeExpired(before:Long)=db.withTransaction{
  val s=repo.snapshot()
  for(e in s.entries.filter{it.deletedAt!=null&&it.deletedAt<before}){
   if(canTrash(s,e))redactEntryReference(e,s)
  }
 }
 companion object{
  fun canTrash(s:Snapshot,e:Entry):Boolean=s.planPayments.none{it.entryId==e.id}&&e.groupId==null&&s.entries.none{it.relatedId==e.id}&&e.source?.endsWith(":fee")!=true&&(e.source==null||s.entries.none{it.source==e.source+":fee"})
  fun canChangeAmount(s:Snapshot,e:Entry):Boolean=canTrash(s,e)&&s.splits.none{it.entryId==e.id}&&!(e.source!=null&&e.kind=="TRANSFER")
  fun validateRate(r:FxQuote){require(r.base!=r.counter&&r.rate.length in 1..50&&r.rate.matches(Regex("[0-9]+(?:\\.[0-9]{1,12})?")));Currency.valueOf(r.base);Currency.valueOf(r.counter);LocalDate.parse(r.day);require(BigDecimal(r.rate).signum()>0)}
  fun converted(s:Snapshot,base:Currency,day:LocalDate):Money?{
   var total=BigDecimal.ZERO
   for(a in s.accounts){
    val m=s.balance(a);val value=BigDecimal.valueOf(m.minor,m.currency.scale)
    val r=if(m.currency==base)BigDecimal.ONE else {
     val direct=s.rates.filter{it.base==m.currency.name&&it.counter==base.name&&it.day<=day.toString()}.maxByOrNull{it.day}
     if(direct==null&&m.minor!=0L)return null
     direct?.let{BigDecimal(it.rate)}?:BigDecimal.ZERO
    }
    total=total.add(value.multiply(r))
   }
   return Money(base,total.setScale(base.scale,RoundingMode.HALF_EVEN).movePointRight(base.scale).longValueExact())
  }
  fun validate(s:Snapshot){
   require(s.categories.size<=5000&&s.rates.size<=10000&&s.quick.size<=1000&&s.splits.size<=100000&&s.revisions.size<=100000)
   require(s.categories.map{it.id}.distinct().size==s.categories.size&&s.rates.map{it.id}.distinct().size==s.rates.size&&s.quick.map{it.id}.distinct().size==s.quick.size&&s.splits.map{it.id}.distinct().size==s.splits.size&&s.revisions.map{it.id}.distinct().size==s.revisions.size)
   s.categories.forEach{c->require((c.color.isEmpty()||c.color.matches(Regex("#[0-9A-Fa-f]{6}")))&&c.name.length in 1..100&&(c.parentId==null||s.categories.any{it.id==c.parentId&&it.parentId==null}))}
   s.rates.forEach(::validateRate)
   s.quick.forEach{q->require(q.minor>0&&q.name.length in 1..100&&q.kind in listOf("INCOME","EXPENSE")&&s.accounts.any{it.id==q.accountId})}
   s.splits.groupBy{it.entryId}.forEach{(id,parts)->val e=s.entries.single{it.id==id};require(e.kind=="EXPENSE"&&parts.size in 2..20&&parts.all{it.minor>0&&it.category.length in 1..100}&&parts.fold(BigInteger.ZERO){a,p->a+BigInteger.valueOf(p.minor)}==BigInteger.valueOf(e.minor))}
   s.revisions.forEach{r->require(s.entries.any{it.id==r.entryId}&&r.previous.length<=8000&&EntryJson.decode(JSONObject(r.previous)).id==r.entryId)}
   s.entries.filter{it.kind=="REFUND"&&it.deletedAt==null}.groupBy{it.relatedId}.forEach{(id,refunds)->val e=s.activeEntries.single{it.id==id};require(e.kind=="EXPENSE"&&refunds.all{it.accountId==e.accountId&&it.currency==e.currency}&&refunds.fold(BigInteger.ZERO){a,p->a+BigInteger.valueOf(p.minor)}<=BigInteger.valueOf(e.minor))}
   s.entries.filter{it.kind in listOf("INTERNAL_TRANSFER_OUT","INTERNAL_TRANSFER_IN")}.forEach{e->
    val other=s.entries.single{it.id==e.relatedId}
    require(e.deletedAt==null&&other.deletedAt==null&&e.groupId==null&&other.groupId==null&&other.relatedId==e.id&&e.accountId!=other.accountId&&e.currency==other.currency&&e.minor==other.minor&&e.minor>0&&other.kind==(if(e.kind=="INTERNAL_TRANSFER_OUT")"INTERNAL_TRANSFER_IN" else "INTERNAL_TRANSFER_OUT"))
   }
   s.entries.filter{it.kind in listOf("FX_OUT","FX_IN")}.forEach{require(it.groupId!=null)}
   s.entries.filter{it.groupId!=null}.groupBy{it.groupId}.forEach{(_,g)->val a=g.single{it.kind=="FX_OUT"};val b=g.single{it.kind=="FX_IN"};val fees=g.filter{it.kind=="EXPENSE"};require(a.currency!=b.currency&&a.accountId!=b.accountId&&g.size in 2..4&&g.size==2+fees.size&&g.all{it.deletedAt==null}&&fees.map{it.accountId}.distinct().size==fees.size&&fees.all{it.minor>0&&((it.accountId==a.accountId&&it.currency==a.currency)||(it.accountId==b.accountId&&it.currency==b.currency))})}
  }
 }
}
