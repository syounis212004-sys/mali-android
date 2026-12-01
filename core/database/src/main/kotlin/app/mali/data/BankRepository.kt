package app.mali.data
import androidx.room.*
@Entity(tableName="bank_senders")
data class BankSender(@PrimaryKey val id:String,val address:String,val accountId:String?,val suffix:String?,val auto:Boolean=false)
@Entity(tableName="bank_events",indices=[Index("received"),Index("referenceKey")])
data class BankEvent(@PrimaryKey val id:String,val sender:String,val body:String?,val received:Long,val status:String="REVIEW",val reason:String="",val entryId:String?=null,val referenceKey:String?=null)
@Entity(tableName="bank_templates")
data class BankTemplate(@PrimaryKey val id:String,val sender:String,val category:String,val auto:Boolean=false)
class BankRepository(private val db:MaliDatabase){
 private val dao=db.dao()
 private val ledger=JournalRepository(db)
 suspend fun sender(s:BankSender)=db.withTransaction{
  require(s.id.length in 1..100&&s.address.length in 1..100&&(s.accountId==null||dao.accounts().any{it.id==s.accountId}));dao.putSender(s)
 }
 suspend fun removeSender(id:String)=db.withTransaction{dao.removeSender(id)}
 suspend fun capture(e:BankEvent):Boolean=db.withTransaction{dao.insertSms(e)!=-1L}
 suspend fun confirm(id:String,entry:Entry,fee:Entry?,referenceKey:String?,template:BankTemplate?,opening:Entry?=null,reportedBalance:Long?=null):Boolean=db.withTransaction{
  val e=dao.sms().single{it.id==id};if(e.status!="REVIEW")return@withTransaction false
  if(referenceKey!=null&&dao.sms().any{it.id!=id&&it.status=="POSTED"&&it.referenceKey==referenceKey}){
   dao.updateSms(e.copy(status="DUPLICATE",reason="reference",body=null));return@withTransaction false
  }
  require(entry.source==id)
  if(opening!=null){require(dao.entries().none{it.accountId==entry.accountId||it.otherId==entry.accountId});check(ledger.post(opening))}
  check(ledger.post(entry))
  if(fee!=null){require(fee.source==id+":fee");check(ledger.post(fee))}
  val mismatch=reportedBalance!=null&&ledger.snapshot().let{s->s.balance(s.accounts.single{it.id==entry.accountId}).minor!=reportedBalance}
  dao.updateSms(e.copy(status="POSTED",entryId=entry.id,referenceKey=referenceKey,reason=if(mismatch)"balance mismatch" else ""))
  if(template!=null)dao.putTemplate(template)
  true
 }
 suspend fun ignore(id:String,rule:IgnoreRule?)=db.withTransaction{
  val e=dao.sms().single{it.id==id};require(e.status=="REVIEW");dao.updateSms(e.copy(status="IGNORED",body=null))
  if(rule!=null)dao.putRule(rule)
 }
 suspend fun redact(id:String)=db.withTransaction{dao.redactSms(id)}
 suspend fun expire(before:Long)=db.withTransaction{dao.expireSms(before)}
 suspend fun removeTemplate(id:String)=db.withTransaction{dao.removeTemplate(id)}
}
