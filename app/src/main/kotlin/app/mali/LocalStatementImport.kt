package app.mali
import app.mali.data.*
import app.mali.ledger.*
import app.mali.money.*
import app.mali.sms.BankParser
import java.time.*
import java.util.Locale
import java.util.UUID
data class LocalStatementPlan(val expected:Snapshot,val results:List<StatementMatchResult>,val entries:List<Entry>,val corrections:List<StatementCorrection> = emptyList(),val balanceCheck:StatementBalanceCheck=StatementBalanceCheck(0,emptyList(),true))
object LocalStatementImport{
 private fun rowDate(row:StatementRow)=row.date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
 fun plan(s:Snapshot,a:Account,rows:List<StatementRow>):LocalStatementPlan{
  require(s.accounts.single{it.id==a.id}==a&&rows.all{it.movement.currency.name==a.currency})
  val c=Currency.valueOf(a.currency)
  val active=s.activeEntries
  val adjustments=active.filter{it.accountId==a.id&&it.kind=="BALANCE_ADJUSTMENT"}.maxOfOrNull{it.date}
  val events=s.sms.filter{it.status in setOf("POSTED","DUPLICATE")&&it.entryId!=null}.groupBy{it.entryId}
  val pending=s.sms.filter{it.status=="REVIEW"&&s.senders.any{l->l.accountId==a.id&&l.address.equals(it.sender,true)&&l.channel==it.channel}}.map{Instant.ofEpochMilli(it.received).atZone(ZoneId.systemDefault()).toLocalDate()}.toSet()
  fun sourceRef(row:StatementRow)=row.reference?.let{BankParser.referenceId("ACCOUNT",a.id,it)}
  fun source(row:StatementRow):String{
   val ref=sourceRef(row)
   val identity=ref?:BankParser.eventId(a.id,rowDate(row),row.movement.minor.toString()+"|"+row.balance?.minor+"|"+row.description)
   return "statement:"+identity
  }
  val existing=active.mapNotNull{e->
   if(e.kind in setOf("OPENING","BALANCE_ADJUSTMENT"))return@mapNotNull null
   val movement=e.journal().postings.singleOrNull{it.accountId==a.id}?.money?:return@mapNotNull null
   val reported=events[e.id].orEmpty().mapNotNull{ev->
    val p=ev.body?.let{BankParsing.parse(ev.sender,it)} as? app.mali.sms.BankResult.Candidate
    if(BankEngine.mapped(s,ev)?.account?.id==a.id)p?.balance else null
   }.distinct().singleOrNull()
   val refs=events[e.id].orEmpty().mapNotNull{ev->
    val p=ev.body?.let{BankParsing.parse(ev.sender,it)} as? app.mali.sms.BankResult.Candidate
    if(BankEngine.mapped(s,ev)?.account?.id==a.id)p?.reference?.let{BankParser.referenceId("ACCOUNT",a.id,it)} else null
   }.distinct()
   val entrySource=e.source
   val ref=if(entrySource?.startsWith("statement:")==true)entrySource.removePrefix("statement:")else refs.singleOrNull()?:events[e.id].orEmpty().mapNotNull{it.referenceKey}.distinct().singleOrNull()
   StatementExisting(e.id,Planning.day(e),movement,ref,reported)
  }
  val transformed=rows.map{it.copy(reference=sourceRef(it))}
  val orig=rows.associateBy{it.rowNumber}
  require(orig.size==rows.size)
  val occupied=s.entries.mapNotNull{it.source}.toSet()
  val exactBySource=active.filter{it.source!=null}.associateBy{it.source}
  val sourceCounts=rows.groupingBy{source(it)}.eachCount()
  val result=StatementMatcher.plan(transformed,existing).map{p->
   val row=orig.getValue(p.row.rowNumber)
   val exact=exactBySource[source(row)]
   val date=rowDate(row)
   val same=exact!=null&&exact.accountId==a.id&&Planning.day(exact)==row.date&&exact.journal().postings.singleOrNull{it.accountId==a.id}?.money==row.movement
   val reason=when{
    date<a.startAt||row.date>LocalDate.now()->"outside account period"
    p.status==StatementMatchStatus.ADD&&sourceCounts[source(row)]!=1->"repeated row identity"
    p.status==StatementMatchStatus.ADD&&adjustments!=null&&date<=adjustments->"prior adjustment must be reconciled"
    p.status==StatementMatchStatus.ADD&&row.date in pending->"unresolved captured event"
    p.status==StatementMatchStatus.ADD&&source(row) in occupied&&!same->"source already exists"
    else->null
   }
   when{
    reason!=null->StatementMatchResult(row,StatementMatchStatus.REVIEW,reason=reason)
    same&&p.status!=StatementMatchStatus.LINK&&sourceCounts[source(row)]==1->StatementMatchResult(row,StatementMatchStatus.LINK,exact!!.id)
    else->p.copy(row=row)
   }
  }
  val entries=result.filter{it.status==StatementMatchStatus.ADD}.map{p->
   val row=p.row
   Entry(UUID.randomUUID().toString(),a.id,null,if(row.movement.minor>0)"UNCLASSIFIED_IN" else "UNCLASSIFIED_OUT",c.name,kotlin.math.abs(row.movement.minor),row.description.ifBlank{"Statement transaction"},"",rowDate(row),source(row))
  }
  require(entries.map{it.source}.distinct().size==entries.size)
  val byRef=existing.filter{it.reference!=null}.groupBy{it.reference}
  val corrections=result.filter{it.status==StatementMatchStatus.REVIEW&&it.reason=="reference conflict"}.mapNotNull{p->
   val row=p.row;val ref=sourceRef(row)?:return@mapNotNull null
   if(sourceCounts[source(row)]!=1||rowDate(row)<a.startAt||row.date>LocalDate.now()||adjustments!=null&&rowDate(row)<=adjustments||row.date in pending)return@mapNotNull null
   val matched=byRef[ref]?.singleOrNull()?:return@mapNotNull null
   val e=active.singleOrNull{it.id==matched.id}?:return@mapNotNull null
   val signed=row.movement.minor
   if(matched.date!=row.date||e.accountId!=a.id||e.currency!=a.currency||e.kind!=(if(signed>0)"UNCLASSIFIED_IN"else"UNCLASSIFIED_OUT")||e.minor==kotlin.math.abs(signed)||e.groupId!=null||e.relatedId!=null||e.personKey.isNotBlank()||s.entries.any{it.relatedId==e.id||e.source!=null&&it.source==e.source+":fee"}||s.splits.any{it.entryId==e.id}||s.planPayments.any{it.entryId==e.id})return@mapNotNull null
   if(e.source!="statement:"+ref&&events[e.id].orEmpty().none{it.referenceKey==ref})return@mapNotNull null
   StatementCorrection(e.id,e.minor,kotlin.math.abs(signed),ref)
  }.distinctBy{it.entryId}
  return LocalStatementPlan(s,result,entries,corrections,StatementBalances.inspect(rows))
 }
}
