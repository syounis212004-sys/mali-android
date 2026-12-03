package app.mali.data
import androidx.room.*
@Entity(tableName="bank_senders")
data class BankSender(@PrimaryKey val id:String,val address:String,val accountId:String?,val suffix:String?,val auto:Boolean=false,
 @ColumnInfo(defaultValue="'SMS'") val channel:String="SMS",val packageName:String?=null,val signerSha256:String?=null,
 @ColumnInfo(defaultValue="0") val approvedAt:Long=0,@ColumnInfo(defaultValue="1") val enabled:Boolean=true)
@Entity(tableName="bank_events",indices=[Index("received"),Index("referenceKey"),Index(value=["channel","deliveryKey"],unique=true)])
data class BankEvent(@PrimaryKey val id:String,val sender:String,val body:String?,val received:Long,val status:String="REVIEW",val reason:String="",val entryId:String?=null,val referenceKey:String?=null,
 @ColumnInfo(defaultValue="'SMS'") val channel:String="SMS",val deliveryKey:String?=null)
@Entity(tableName="bank_templates")
data class BankTemplate(@PrimaryKey val id:String,val sender:String,val category:String,val auto:Boolean=false)
class BankRepository(private val db:MaliDatabase){
 private val dao=db.dao()
 private val ledger=JournalRepository(db)
 suspend fun sender(s:BankSender)=db.withTransaction{
  require(s.id.length in 1..100&&s.address.length in 1..100&&(s.accountId==null||dao.accounts().any{it.id==s.accountId}));require(s.channel in setOf("SMS","NOTIFICATION")&&(s.channel=="SMS"||s.packageName?.isNotBlank()==true&&s.signerSha256?.isNotBlank()==true&&s.accountId!=null));dao.putSender(s)
 }
 suspend fun createMappedAccount(a:Account,s:BankSender)=db.withTransaction{
  require(s.accountId==a.id&&s.id.length in 1..100&&s.address.length in 1..100)
  ledger.addAccount(a,null);dao.putSender(s)
 }
 suspend fun removeSender(id:String)=db.withTransaction{dao.removeSender(id)}
 suspend fun capture(e:BankEvent):Boolean=db.withTransaction{dao.insertSms(e)!=-1L}
 suspend fun confirm(id:String,entry:Entry,fee:Entry?,referenceKey:String?,templates:List<BankTemplate>,opening:Entry?=null,reportedBalance:Long?=null,referenceAliases:Set<String> = emptySet()):Boolean=db.withTransaction{
  val e=dao.sms().single{it.id==id};if(e.status!="REVIEW")return@withTransaction false
  if(referenceKey!=null){
   val matches=dao.sms().filter{it.id!=id&&it.status=="POSTED"&&(it.referenceKey==referenceKey||it.referenceKey in referenceAliases)}
   if(matches.size>1){dao.updateSms(e.copy(reason="reference conflict"));return@withTransaction false}
   val old=matches.singleOrNull()
   if(old!=null){
    val previous=dao.entries().firstOrNull{it.id==old.entryId}
    val oldFee=dao.entries().firstOrNull{it.source==old.id+":fee"}
    val same=kotlin.math.abs(old.received-e.received)<=72L*3600000&&previous!=null&&previous.deletedAt==null&&previous.kind==entry.kind&&previous.minor==entry.minor&&previous.currency==entry.currency&&previous.accountId==entry.accountId&&oldFee?.minor==fee?.minor
    dao.updateSms(if(same)e.copy(status="DUPLICATE",reason="reference",body=null,entryId=previous?.id,referenceKey=referenceKey)else e.copy(reason="reference conflict"))
    return@withTransaction false
   }
  }
  require(entry.source==id)
  if(opening!=null){require(dao.entries().none{it.accountId==entry.accountId||it.otherId==entry.accountId});check(ledger.post(opening))}
  check(ledger.post(entry))
  if(fee!=null){require(fee.source==id+":fee");check(ledger.post(fee))}
  val mismatch=mismatch(entry.accountId,e.received,reportedBalance)
  dao.updateSms(e.copy(status="POSTED",entryId=entry.id,referenceKey=referenceKey,reason=if(mismatch)"balance mismatch" else ""))
  templates.forEach{dao.putTemplate(it)}
  true
 }
 suspend fun confirmTransfer(outId:String,inId:String,entries:List<Entry>,outReference:String,inReference:String,templates:List<BankTemplate>,debitBalance:Long?=null,creditBalance:Long?=null):Boolean=db.withTransaction{
  require(outId!=inId&&entries.size in 1..3)
  val events=dao.sms();val out=events.single{it.id==outId};val incoming=events.single{it.id==inId}
  if(out.status!="REVIEW"||incoming.status!="REVIEW")return@withTransaction false
  if(events.any{it.status=="POSTED"&&it.referenceKey in setOf(outReference,inReference)})return@withTransaction false
  entries.forEach{check(ledger.post(it))}
  val outEntry=entries.first();val inEntry=entries.firstOrNull{it.kind=="FX_IN"}?:outEntry
  dao.updateSms(out.copy(status="POSTED",entryId=outEntry.id,referenceKey=outReference,reason=if(mismatch(outEntry.accountId,out.received,debitBalance))"balance mismatch" else ""))
  dao.updateSms(incoming.copy(status="POSTED",entryId=inEntry.id,referenceKey=inReference,reason=if(mismatch(inEntry.otherId?:inEntry.accountId,incoming.received,creditBalance))"balance mismatch" else ""))
  templates.forEach{dao.putTemplate(it)}
  true
 }
 suspend fun confirmRefund(eventId:String,originalId:String,amount:Long,title:String,referenceKey:String?,reportedBalance:Long?=null,expectedAccountId:String,expectedCurrency:String):Boolean=db.withTransaction{
  val events=dao.sms();val event=events.single{it.id==eventId};if(event.status!="REVIEW")return@withTransaction false
  if(referenceKey!=null&&events.any{it.status=="POSTED"&&it.referenceKey==referenceKey})return@withTransaction false
  val s=ledger.snapshot();val original=s.activeEntries.single{it.id==originalId}
  require(original.accountId==expectedAccountId&&original.currency==expectedCurrency&&original.kind=="EXPENSE"&&original.groupId==null&&amount>0&&s.splits.none{it.entryId==original.id})
  val previous=s.activeEntries.filter{it.kind=="REFUND"&&it.relatedId==original.id}.fold(java.math.BigInteger.ZERO){sum,x->sum+java.math.BigInteger.valueOf(x.minor)}
  require(previous+java.math.BigInteger.valueOf(amount)<=java.math.BigInteger.valueOf(original.minor))
  val entry=Entry(java.util.UUID.randomUUID().toString(),original.accountId,null,"REFUND",original.currency,amount,title.take(150),original.category,event.received,event.id,relatedId=original.id)
  check(ledger.post(entry));dao.updateSms(event.copy(status="POSTED",entryId=entry.id,referenceKey=referenceKey,reason=if(mismatch(entry.accountId,event.received,reportedBalance))"balance mismatch" else ""));true
 }
 private suspend fun mismatch(accountId:String,date:Long,reported:Long?):Boolean{
  if(reported==null)return false
  val s=ledger.snapshot()
  val a=s.accounts.single{it.id==accountId}
  val balance=app.mali.ledger.Ledger.balance(accountId,app.mali.money.Currency.valueOf(a.currency),s.activeEntries.filter{it.date<=date}.map{it.journal()})
  return balance.minor!=reported
 }
 suspend fun ignore(id:String,rule:IgnoreRule?)=db.withTransaction{
  val e=dao.sms().single{it.id==id};require(e.status=="REVIEW");dao.updateSms(e.copy(status="IGNORED",body=null))
  if(rule!=null)dao.putRule(rule)
 }
 suspend fun redact(id:String)=db.withTransaction{dao.redactSms(id)}
 suspend fun expire(before:Long)=db.withTransaction{dao.expireSms(before)}
 suspend fun removeTemplate(id:String)=db.withTransaction{dao.removeTemplate(id)}
}
