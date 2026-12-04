package app.mali.data
import androidx.room.*
@Entity(tableName="bank_senders")
data class BankSender(@PrimaryKey val id:String,val address:String,val accountId:String?,val suffix:String?,val auto:Boolean=false,
 @ColumnInfo(defaultValue="'SMS'") val channel:String="SMS",val packageName:String?=null,val signerSha256:String?=null,
 @ColumnInfo(defaultValue="0") val approvedAt:Long=0,@ColumnInfo(defaultValue="1") val enabled:Boolean=true)
@Entity(tableName="bank_events",indices=[Index("received"),Index("referenceKey"),Index(value=["channel","deliveryKey"],unique=true),Index(value=["hmacKeyId","bodyHmac"])])
data class BankEvent(@PrimaryKey val id:String,val sender:String,val body:String?,val received:Long,val status:String="REVIEW",val reason:String="",val entryId:String?=null,val referenceKey:String?=null,
 @ColumnInfo(defaultValue="'SMS'") val channel:String="SMS",val deliveryKey:String?=null,val bodyHmac:String?=null,val hmacKeyId:String?=null,val patternKey:String?=null,val merchantKey:String?=null)
@Entity(tableName="bank_templates")
data class BankTemplate(@PrimaryKey val id:String,val sender:String,val category:String,val auto:Boolean=false,@ColumnInfo(defaultValue="0") val blocked:Boolean=false,val feeMode:String?=null)
class BankRepository(private val db:MaliDatabase){
 private val dao=db.dao()
 private val ledger=JournalRepository(db)
 suspend fun ensureDedupKeys():List<DedupKey> = db.withTransaction{
  val keys=dao.dedupKeys()
  if(keys.isNotEmpty())return@withTransaction keys
  val secret=ByteArray(32).also(java.security.SecureRandom()::nextBytes)
  val key=try{DedupKey(java.util.UUID.randomUUID().toString(),secret.joinToString(""){"%02x".format(it)})}finally{secret.fill(0)}
  dao.insertDedupKey(key);listOf(key)
 }
 suspend fun scrubSensitive(isSensitive:(String)->Boolean)=db.withTransaction{
  dao.sms().forEach{e->if(e.body?.let(isSensitive)==true){
   dao.updateSms(e.copy(body=null,status=if(e.status=="REVIEW")"IGNORED" else e.status,reason=if(e.status=="REVIEW")"redacted sensitive" else e.reason,bodyHmac=null,hmacKeyId=null))
  }}
 }
 suspend fun sender(s:BankSender)=db.withTransaction{
  require(s.id.length in 1..100&&s.address.length in 1..100&&(s.accountId==null||dao.accounts().any{it.id==s.accountId}));require(s.channel in setOf("SMS","NOTIFICATION")&&(s.channel=="SMS"||s.packageName?.isNotBlank()==true&&s.signerSha256?.isNotBlank()==true&&s.accountId!=null));dao.putSender(s)
 }
 suspend fun createMappedAccount(a:Account,s:BankSender)=db.withTransaction{
  require(s.accountId==a.id&&s.id.length in 1..100&&s.address.length in 1..100)
  ledger.addAccount(a,null);dao.putSender(s)
 }
 suspend fun removeSender(id:String)=db.withTransaction{dao.removeSender(id)}
 suspend fun unresolvedCount():Int=dao.unresolvedCount()
 suspend fun capture(e:BankEvent):Boolean=db.withTransaction{dao.insertSms(e)!=-1L}
 /** An official statement row already booked with the same reference is not a second movement. */
 suspend fun linkStatementEvidence(eventId:String,entryId:String,referenceKey:String,accountId:String,minor:Long,income:Boolean):Boolean=db.withTransaction{
  val e=dao.sms().singleOrNull{it.id==eventId&&it.status=="REVIEW"}?:return@withTransaction false
  val entry=dao.entries().singleOrNull{it.id==entryId&&it.deletedAt==null&&it.source=="statement:"+referenceKey}?:return@withTransaction false
  val day=java.time.Instant.ofEpochMilli(e.received).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
  require(entry.accountId==accountId&&entry.minor==minor&&minor>0&&entry.kind==(if(income)"UNCLASSIFIED_IN" else "UNCLASSIFIED_OUT")&&Planning.day(entry)==day)
  dao.updateSms(e.copy(status="DUPLICATE",entryId=entry.id,referenceKey=referenceKey,reason="statement reference"))
  true
 }
 suspend fun confirm(id:String,entry:Entry,fee:Entry?,referenceKey:String?,templates:List<BankTemplate>,opening:Entry?=null,reportedBalance:Long?=null,referenceAliases:Set<String> = emptySet()):Boolean=db.withTransaction{
  val e=dao.sms().single{it.id==id};if(e.status!="REVIEW")return@withTransaction false
  if(referenceKey!=null){
   val matches=dao.sms().filter{it.id!=id&&it.status=="POSTED"&&(it.referenceKey==referenceKey||it.referenceKey in referenceAliases)}
   if(matches.size>1){dao.updateSms(e.copy(reason="reference conflict"));return@withTransaction false}
   val old=matches.singleOrNull()
   if(old!=null){
    val previous=dao.entries().firstOrNull{it.id==old.entryId}
    val oldFee=dao.entries().firstOrNull{it.source==old.id+":fee"}
    val ordinary=previous!=null&&(previous.kind==entry.kind||previous.kind=="INTERNAL_TRANSFER_OUT"&&entry.kind=="UNCLASSIFIED_OUT"||previous.kind=="INTERNAL_TRANSFER_IN"&&entry.kind=="UNCLASSIFIED_IN")&&previous.minor==entry.minor&&oldFee?.minor==fee?.minor
    val cashExchange=previous!=null&&previous.kind=="TRANSFER"&&entry.kind=="UNCLASSIFIED_OUT"&&fee==null&&(oldFee==null||oldFee.relatedId==previous.id&&oldFee.deletedAt==null)&&runCatching{Math.addExact(previous.minor,oldFee?.minor?:0L)}.getOrNull()==entry.minor
    val debtTransfer=previous!=null&&previous.kind=="TRANSFER"&&previous.personKey.isNotBlank()&&previous.minor==entry.minor&&fee==null&&oldFee==null&&(
     entry.kind=="UNCLASSIFIED_OUT"&&previous.accountId==entry.accountId&&previous.otherId?.startsWith("person-debt:")==true||
     entry.kind=="UNCLASSIFIED_IN"&&previous.otherId==entry.accountId&&previous.accountId.startsWith("person-debt:"))
    val reclassified=previous!=null&&previous.minor==entry.minor&&oldFee?.minor==fee?.minor&&((previous.kind=="EXPENSE"&&entry.kind=="UNCLASSIFIED_OUT")||(previous.kind=="INCOME"&&entry.kind=="UNCLASSIFIED_IN"))&&dao.revisions().any{it.entryId==previous.id&&it.action=="CLASSIFY"}
    val same=kotlin.math.abs(old.received-e.received)<=72L*3600000&&previous!=null&&previous.deletedAt==null&&previous.currency==entry.currency&&((ordinary||cashExchange||reclassified)&&previous.accountId==entry.accountId||debtTransfer)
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
 /** Convert already-booked legs to a linked internal transfer; no additional postings. */
 suspend fun linkPostedTransfer(outId:String,inId:String):Boolean=db.withTransaction{
  if(outId==inId)return@withTransaction false
  val s=ledger.snapshot()
  val out=s.sms.singleOrNull{it.id==outId&&it.status=="POSTED"&&it.reason in setOf("","balance mismatch")}?:return@withTransaction false
  val incoming=s.sms.singleOrNull{it.id==inId&&it.status=="POSTED"&&it.reason in setOf("","balance mismatch")}?:return@withTransaction false
  if(out.referenceKey==null||incoming.referenceKey==null)return@withTransaction false
  val d=s.activeEntries.singleOrNull{it.id==out.entryId&&it.kind=="UNCLASSIFIED_OUT"&&it.source==outId}?:return@withTransaction false
  val c=s.activeEntries.singleOrNull{it.id==incoming.entryId&&it.kind=="UNCLASSIFIED_IN"&&it.source==inId}?:return@withTransaction false
  if(d.accountId==c.accountId||d.currency!=c.currency||d.minor!=c.minor||d.relatedId!=null||c.relatedId!=null||d.category.isNotBlank()||c.category.isNotBlank()||s.entries.any{it.source==outId+":fee"||it.source==inId+":fee"}||s.revisions.any{it.entryId==d.id||it.entryId==c.id})return@withTransaction false
  val nd=d.copy(kind="INTERNAL_TRANSFER_OUT",relatedId=c.id)
  val nc=c.copy(kind="INTERNAL_TRANSFER_IN",relatedId=d.id)
  JournalRepository.validateSnapshot(s.copy(entries=s.entries.map{when(it.id){d.id->nd;c.id->nc;else->it}}))
  val now=System.currentTimeMillis()
  listOf(d,c).forEach{dao.insertRevision(EntryRevision(java.util.UUID.randomUUID().toString(),it.id,EntryJson.encode(it).toString(),now,"LINK_TRANSFER"))}
  dao.updateEntry(nd);dao.updateEntry(nc)
  true
 }
 suspend fun confirmTransfer(outId:String,inId:String,entries:List<Entry>,outReference:String,inReference:String,templates:List<BankTemplate>,debitBalance:Long?=null,creditBalance:Long?=null):Boolean=db.withTransaction{
  require(outId!=inId&&entries.size in 1..4)
  val principal=entries.first()
  val fxIn=entries.singleOrNull{it.kind=="FX_IN"}
  require(principal.kind in setOf("TRANSFER","FX_OUT")&&principal.source==outId)
  val dest=if(principal.kind=="TRANSFER"){require(fxIn==null&&principal.groupId==null);checkNotNull(principal.otherId)}else{
   require(fxIn!=null&&fxIn.source==inId&&principal.currency!=fxIn.currency&&principal.groupId!=null&&principal.groupId==fxIn.groupId);fxIn.accountId
  }
  require(dest!=principal.accountId)
  val fees=entries.filter{it.kind=="EXPENSE"}
  require(entries.size==1+(if(fxIn==null)0 else 1)+fees.size&&fees.size<=2&&fees.map{it.accountId}.distinct().size==fees.size)
  require(fees.all{f->f.minor>0&&f.groupId==principal.groupId&&((f.accountId==principal.accountId&&f.currency==principal.currency&&f.source==outId+":fee")||(f.accountId==dest&&f.currency==(fxIn?.currency?:principal.currency)&&f.source==inId+":fee"))})
  val events=dao.sms();val out=events.single{it.id==outId};val incoming=events.single{it.id==inId}
  if(out.status!="REVIEW"||incoming.status!="REVIEW")return@withTransaction false
  if(events.any{it.status=="POSTED"&&it.referenceKey in setOf(outReference,inReference)}){
   dao.updateSms(out.copy(reason="reference conflict"));dao.updateSms(incoming.copy(reason="reference conflict"));return@withTransaction false
  }
  entries.forEach{check(ledger.post(it))}
  val outEntry=entries.first();val inEntry=entries.firstOrNull{it.kind=="FX_IN"}?:outEntry
  dao.updateSms(out.copy(status="POSTED",entryId=outEntry.id,referenceKey=outReference,reason=if(mismatch(outEntry.accountId,out.received,debitBalance))"balance mismatch" else ""))
  dao.updateSms(incoming.copy(status="POSTED",entryId=inEntry.id,referenceKey=inReference,reason=if(mismatch(inEntry.otherId?:inEntry.accountId,incoming.received,creditBalance,inEntry.id))"balance mismatch" else ""))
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
 private suspend fun mismatch(accountId:String,date:Long,reported:Long?,includedEntryId:String?=null):Boolean{
  if(reported==null)return false
  val s=ledger.snapshot()
  val a=s.accounts.single{it.id==accountId}
  val balance=app.mali.ledger.Ledger.balance(accountId,app.mali.money.Currency.valueOf(a.currency),s.activeEntries.filter{it.date<=date||it.id==includedEntryId}.map{it.journal()})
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
