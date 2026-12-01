package app.mali.data
import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.mali.money.*
import app.mali.ledger.*
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
@Entity(tableName="accounts")
data class Account(@PrimaryKey val id:String,val name:String,val currency:String,val type:String)
@Entity(tableName="entries",indices=[Index(value=["source"],unique=true),Index("accountId"),Index("date")])
data class Entry(@PrimaryKey val id:String,val accountId:String,val otherId:String?,val kind:String,val currency:String,val minor:Long,val title:String,val category:String,val date:Long,val source:String?=null){
 fun journal()=Journal.create(id,accountId,otherId,Kind.valueOf(kind),Money(Currency.valueOf(currency),minor))
}
@Entity(tableName="budgets")
data class Budget(@PrimaryKey val id:String,val category:String,val currency:String,val minor:Long)
@Entity(tableName="rules")
data class IgnoreRule(@PrimaryKey val id:String,val label:String)
data class Snapshot(val accounts:List<Account> = emptyList(),val entries:List<Entry> = emptyList(),val budgets:List<Budget> = emptyList(),val rules:List<IgnoreRule> = emptyList(),val senders:List<BankSender> = emptyList(),val sms:List<BankEvent> = emptyList(),val templates:List<BankTemplate> = emptyList()){
 fun balance(a:Account)=Ledger.balance(a.id,Currency.valueOf(a.currency),entries.map{it.journal()})
}
@Dao
interface MaliDao{
 @Query("SELECT * FROM accounts ORDER BY name") suspend fun accounts():List<Account>
 @Query("SELECT * FROM entries ORDER BY date DESC,id DESC") suspend fun entries():List<Entry>
 @Query("SELECT * FROM budgets ORDER BY category") suspend fun budgets():List<Budget>
 @Query("SELECT * FROM rules") suspend fun rules():List<IgnoreRule>
 @Query("SELECT * FROM bank_senders ORDER BY id") suspend fun senders():List<BankSender>
 @Query("SELECT * FROM bank_events ORDER BY received DESC") suspend fun sms():List<BankEvent>
 @Query("SELECT * FROM bank_templates") suspend fun templates():List<BankTemplate>
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putSender(s:BankSender)
 @Query("DELETE FROM bank_senders WHERE id=:id") suspend fun removeSender(id:String)
 @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun insertSms(e:BankEvent):Long
 @Update suspend fun updateSms(e:BankEvent)
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putTemplate(t:BankTemplate)
 @Query("DELETE FROM bank_templates WHERE id=:id") suspend fun removeTemplate(id:String)
 @Query("DELETE FROM bank_senders") suspend fun clearSenders()
 @Query("DELETE FROM bank_events") suspend fun clearSms()
 @Query("DELETE FROM bank_templates") suspend fun clearTemplates()
 @Query("UPDATE bank_events SET body=NULL WHERE id=:id AND status!='REVIEW'") suspend fun redactSms(id:String)
 @Query("UPDATE bank_events SET body=NULL WHERE received<:before AND status!='REVIEW'") suspend fun expireSms(before:Long)
 @Insert suspend fun insertAccount(a:Account)
 @Insert suspend fun insertEntry(e:Entry)
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putBudget(b:Budget)
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putRule(r:IgnoreRule)
 @Query("DELETE FROM rules WHERE id=:id") suspend fun removeRule(id:String)
 @Query("DELETE FROM entries") suspend fun clearEntries()
 @Query("DELETE FROM accounts") suspend fun clearAccounts()
 @Query("DELETE FROM budgets") suspend fun clearBudgets()
 @Query("DELETE FROM rules") suspend fun clearRules()
}
@Database(entities=[Account::class,Entry::class,Budget::class,IgnoreRule::class,BankSender::class,BankEvent::class,BankTemplate::class],version=2,exportSchema=true)
abstract class MaliDatabase:RoomDatabase(){
 abstract fun dao():MaliDao
 companion object{
  val MIGRATION_1_2=object:Migration(1,2){
   override fun migrate(db:SupportSQLiteDatabase){
    db.execSQL("CREATE TABLE IF NOT EXISTS bank_senders (id TEXT NOT NULL PRIMARY KEY, address TEXT NOT NULL, accountId TEXT, suffix TEXT, auto INTEGER NOT NULL)")
    db.execSQL("CREATE TABLE IF NOT EXISTS bank_events (id TEXT NOT NULL PRIMARY KEY, sender TEXT NOT NULL, body TEXT, received INTEGER NOT NULL, status TEXT NOT NULL, reason TEXT NOT NULL, entryId TEXT, referenceKey TEXT)")
    db.execSQL("CREATE INDEX IF NOT EXISTS index_bank_events_received ON bank_events(received)")
    db.execSQL("CREATE INDEX IF NOT EXISTS index_bank_events_referenceKey ON bank_events(referenceKey)")
    db.execSQL("CREATE TABLE IF NOT EXISTS bank_templates (id TEXT NOT NULL PRIMARY KEY, sender TEXT NOT NULL, category TEXT NOT NULL, auto INTEGER NOT NULL)")
   }
  }
  fun open(context:Context,password:ByteArray,name:String="mali.db"):MaliDatabase{
   System.loadLibrary("sqlcipher")
   return Room.databaseBuilder(context.applicationContext,MaliDatabase::class.java,name).openHelperFactory(SupportOpenHelperFactory(password.copyOf())).addMigrations(MIGRATION_1_2).build()
  }
 }
}
class JournalRepository(private val db:MaliDatabase){
 private val dao=db.dao()
 private suspend fun read()=Snapshot(dao.accounts(),dao.entries(),dao.budgets(),dao.rules(),dao.senders(),dao.sms(),dao.templates())
 suspend fun snapshot()=db.withTransaction{read()}
 suspend fun addAccount(a:Account,opening:Entry?)=db.withTransaction{
  require(a.id.isNotBlank()&&!a.id.startsWith("@")&&a.name.isNotBlank()&&a.name.length<=100);Currency.valueOf(a.currency)
  dao.insertAccount(a)
  if(opening!=null){require(opening.accountId==a.id&&opening.currency==a.currency&&opening.kind==Kind.OPENING.name);opening.journal();dao.insertEntry(opening)}
 }
 suspend fun post(e:Entry):Boolean=db.withTransaction{
  val s=read()
  if(e.source!=null&&s.entries.any{it.source==e.source})return@withTransaction false
  validateEntry(e,s.accounts)
  val next=s.entries+e
  validateTotals(s.accounts,next)
  dao.insertEntry(e);true
 }
 suspend fun budget(b:Budget)=db.withTransaction{validateBudget(b);dao.putBudget(b)}
 suspend fun rule(r:IgnoreRule)=db.withTransaction{require(r.id.matches(Regex("[a-f0-9]{64}")));dao.putRule(r)}
 suspend fun removeRule(id:String)=db.withTransaction{dao.removeRule(id)}
 suspend fun merge(s:Snapshot)=db.withTransaction{
  val old=read()
  fun <T> combine(a:List<T>,b:List<T>,id:(T)->String):List<T>{
   val map=a.associateBy(id).toMutableMap()
   b.forEach{item->val previous=map[id(item)];require(previous==null||previous==item){"Backup conflict"};map[id(item)]=item}
   return map.values.toList()
  }
  replace(Snapshot(combine(old.accounts,s.accounts){it.id},combine(old.entries,s.entries){it.id},combine(old.budgets,s.budgets){it.id},combine(old.rules,s.rules){it.id},combine(old.senders,s.senders){it.id},combine(old.sms,s.sms){it.id},combine(old.templates,s.templates){it.id}))
 }
 suspend fun replace(s:Snapshot)=db.withTransaction{
  validateSnapshot(s)
  dao.clearEntries();dao.clearAccounts();dao.clearBudgets();dao.clearRules();dao.clearSenders();dao.clearSms();dao.clearTemplates()
  s.accounts.forEach{dao.insertAccount(it)};s.entries.forEach{dao.insertEntry(it)};s.budgets.forEach{dao.putBudget(it)};s.rules.forEach{dao.putRule(it)};s.senders.forEach{dao.putSender(it)};s.sms.forEach{check(dao.insertSms(it)!=-1L)};s.templates.forEach{dao.putTemplate(it)}
 }
 companion object{
  fun validateEntry(e:Entry,accounts:List<Account>){
   require(e.title.length in 1..150 && e.category.length<=100 && e.date>=0)
   val a=accounts.single{it.id==e.accountId};require(a.currency==e.currency)
   if(e.kind==Kind.TRANSFER.name){val b=accounts.single{it.id==e.otherId};require(b.currency==e.currency)}else require(e.otherId==null)
   e.journal()
  }
  fun validateBudget(b:Budget){require(b.minor>0&&b.category.length in 1..100);Currency.valueOf(b.currency)}
  fun validateTotals(accounts:List<Account>,entries:List<Entry>){
   val js=entries.map{it.journal()}
   accounts.forEach{Ledger.balance(it.id,Currency.valueOf(it.currency),js)}
   Currency.entries.forEach{c->listOf(Kind.INCOME,Kind.EXPENSE).forEach{Ledger.total(it,c,js)}}
   Currency.entries.forEach{c->accounts.filter{it.currency==c.name}.fold(Money(c,0)){sum,a->sum+Ledger.balance(a.id,c,js)}}
  }
  fun validateSnapshot(s:Snapshot){
   require(s.accounts.size<=1000&&s.entries.size<=50000&&s.budgets.size<=1000&&s.rules.size<=1000)
   require(s.accounts.map{it.id}.distinct().size==s.accounts.size&&s.entries.map{it.id}.distinct().size==s.entries.size&&s.entries.mapNotNull{it.source}.let{it.size==it.distinct().size})
   s.accounts.forEach{require(it.id.isNotBlank()&&!it.id.startsWith("@")&&it.name.length in 1..100);Currency.valueOf(it.currency)}
   s.entries.forEach{validateEntry(it,s.accounts)};s.budgets.forEach(::validateBudget);s.rules.forEach{require(it.id.matches(Regex("[a-f0-9]{64}")))}
   require(s.senders.size<=1000&&s.sms.size<=50000&&s.templates.size<=10000)
   require(s.senders.map{it.id}.distinct().size==s.senders.size&&s.sms.map{it.id}.distinct().size==s.sms.size&&s.templates.map{it.id}.distinct().size==s.templates.size)
   s.senders.forEach{require(it.id.length in 1..100&&it.address.length in 1..100&&(it.accountId==null||s.accounts.any{a->a.id==it.accountId}))}
   s.sms.forEach{require(it.id.matches(Regex("[a-f0-9]{64}"))&&it.sender.length in 1..100&&it.received>=0&&(it.body?.length?:0)<=4096&&it.status in setOf("REVIEW","POSTED","IGNORED","DUPLICATE")&&(it.entryId==null||s.entries.any{e->e.id==it.entryId}))}
   s.templates.forEach{require(it.id.matches(Regex("[a-f0-9]{64}"))&&it.category.length<=100&&it.sender.length in 1..100)}
   validateTotals(s.accounts,s.entries)
  }
 }
}
