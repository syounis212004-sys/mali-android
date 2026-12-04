package app.mali.data
import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.mali.money.*
import app.mali.ledger.*
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
@Entity(tableName="accounts")
data class Account(@PrimaryKey val id:String,val name:String,val currency:String,val type:String,@ColumnInfo(defaultValue="0") val startAt:Long=0)
@Entity(tableName="entries",indices=[Index(value=["source"],unique=true),Index("accountId"),Index("date")])
data class Entry(@PrimaryKey val id:String,val accountId:String,val otherId:String?,val kind:String,val currency:String,val minor:Long,val title:String,val category:String,val date:Long,val source:String?=null,val groupId:String?=null,val relatedId:String?=null,val deletedAt:Long?=null,@ColumnInfo(defaultValue="\'\'") val notes:String="",@ColumnInfo(defaultValue="''") val personKey:String="",@ColumnInfo(defaultValue="''") val personName:String=""){
 fun journal()=Journal.create(id,accountId,otherId,Kind.valueOf(kind),Money(Currency.valueOf(currency),minor))
}
@Entity(tableName="budgets")
data class Budget(@PrimaryKey val id:String,val category:String,val currency:String,val minor:Long)
@Entity(tableName="rules")
data class IgnoreRule(@PrimaryKey val id:String,val label:String)
@Entity(tableName="dedup_keys")
data class DedupKey(@PrimaryKey val id:String,val secret:String){
 override fun toString()="DedupKey(redacted)"
}
data class Snapshot(val accounts:List<Account> = emptyList(),val entries:List<Entry> = emptyList(),val budgets:List<Budget> = emptyList(),val rules:List<IgnoreRule> = emptyList(),val senders:List<BankSender> = emptyList(),val sms:List<BankEvent> = emptyList(),val templates:List<BankTemplate> = emptyList(),val categories:List<FinanceCategory> = emptyList(),val rates:List<FxQuote> = emptyList(),val quick:List<QuickEntry> = emptyList(),val splits:List<ExpenseSplit> = emptyList(),val revisions:List<EntryRevision> = emptyList(),val plans:List<PlanItem> = emptyList(),val planPayments:List<PlanPayment> = emptyList(),val budgetPolicies:List<BudgetPolicy> = emptyList(),val receipts:List<Receipt> = emptyList(),val dedupKeys:List<DedupKey> = emptyList()){
 val activeEntries get()=entries.filter{it.deletedAt==null}
 fun balance(a:Account)=Ledger.balance(a.id,Currency.valueOf(a.currency),activeEntries.map{it.journal()})
}
@Dao
interface MaliDao{
 @Query("SELECT * FROM dedup_keys ORDER BY id") suspend fun dedupKeys():List<DedupKey>
 @Insert suspend fun insertDedupKey(key:DedupKey)
 @Query("DELETE FROM dedup_keys") suspend fun clearDedupKeys()
 @Query("SELECT * FROM receipts") suspend fun receipts():List<Receipt>
 @Insert suspend fun putReceipt(r:Receipt)
 @Query("DELETE FROM receipts WHERE id=:id") suspend fun removeReceipt(id:String)
 @Query("DELETE FROM receipts WHERE entryId=:id") suspend fun clearEntryReceipts(id:String)
 @Query("DELETE FROM receipts") suspend fun clearReceipts()
 @Query("SELECT * FROM plan_items ORDER BY due,id") suspend fun plans():List<PlanItem>
 @Query("SELECT * FROM plan_payments") suspend fun planPayments():List<PlanPayment>
 @Query("SELECT * FROM budget_policies") suspend fun budgetPolicies():List<BudgetPolicy>
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putPlan(p:PlanItem)
 @Insert suspend fun putPlanPayment(p:PlanPayment)
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putBudgetPolicy(p:BudgetPolicy)
 @Query("DELETE FROM plan_items WHERE id=:id") suspend fun removePlan(id:String)
 @Query("DELETE FROM plan_items") suspend fun clearPlans()
 @Query("DELETE FROM plan_payments") suspend fun clearPlanPayments()
 @Query("DELETE FROM budget_policies") suspend fun clearBudgetPolicies()
 @Query("SELECT * FROM accounts ORDER BY name") suspend fun accounts():List<Account>
 @Query("SELECT * FROM entries ORDER BY date DESC,id DESC") suspend fun entries():List<Entry>
 @Query("SELECT * FROM budgets ORDER BY category") suspend fun budgets():List<Budget>
 @Query("SELECT * FROM rules") suspend fun rules():List<IgnoreRule>
 @Query("SELECT * FROM finance_categories ORDER BY name") suspend fun categories():List<FinanceCategory>
 @Query("SELECT * FROM fx_quotes ORDER BY day DESC") suspend fun rates():List<FxQuote>
 @Query("SELECT * FROM quick_entries ORDER BY name") suspend fun quick():List<QuickEntry>
 @Query("SELECT * FROM expense_splits") suspend fun splits():List<ExpenseSplit>
 @Query("SELECT * FROM entry_revisions ORDER BY date DESC") suspend fun revisions():List<EntryRevision>
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putCategory(v:FinanceCategory)
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putRate(v:FxQuote)
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putQuick(v:QuickEntry)
 @Insert suspend fun insertSplit(v:ExpenseSplit)
 @Insert suspend fun insertRevision(v:EntryRevision)
 @Update suspend fun updateEntry(e:Entry)
 @Query("DELETE FROM entries WHERE id=:id") suspend fun deleteEntry(id:String)
 @Query("DELETE FROM expense_splits WHERE entryId=:id") suspend fun clearEntrySplits(id:String)
 @Query("DELETE FROM entry_revisions WHERE entryId=:id") suspend fun clearEntryRevisions(id:String)
 @Query("DELETE FROM finance_categories") suspend fun clearCategories()
 @Query("DELETE FROM fx_quotes") suspend fun clearRates()
 @Query("DELETE FROM quick_entries") suspend fun clearQuick()
 @Query("DELETE FROM expense_splits") suspend fun clearSplits()
 @Query("DELETE FROM entry_revisions") suspend fun clearRevisions()
 @Query("SELECT * FROM bank_senders ORDER BY id") suspend fun senders():List<BankSender>
 @Query("SELECT * FROM bank_events ORDER BY received DESC") suspend fun sms():List<BankEvent>
 @Query("SELECT COUNT(*) FROM bank_events WHERE status = 'REVIEW'") suspend fun unresolvedCount():Int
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
@Database(entities=[Account::class,Entry::class,Budget::class,IgnoreRule::class,BankSender::class,BankEvent::class,BankTemplate::class,FinanceCategory::class,FxQuote::class,QuickEntry::class,ExpenseSplit::class,EntryRevision::class,PlanItem::class,PlanPayment::class,BudgetPolicy::class,Receipt::class,DedupKey::class],version=6,exportSchema=true)
abstract class MaliDatabase:RoomDatabase(){
 abstract fun dao():MaliDao
 companion object{
  val MIGRATION_1_2=object:Migration(1,2){
   override fun migrate(db:SupportSQLiteDatabase){
    db.execSQL("ALTER TABLE entries ADD COLUMN groupId TEXT")
    db.execSQL("ALTER TABLE entries ADD COLUMN relatedId TEXT")
    db.execSQL("ALTER TABLE entries ADD COLUMN deletedAt INTEGER")
    db.execSQL("ALTER TABLE entries ADD COLUMN notes TEXT NOT NULL DEFAULT ''")
    db.execSQL("CREATE TABLE IF NOT EXISTS finance_categories (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, parentId TEXT)")
    db.execSQL("CREATE TABLE IF NOT EXISTS fx_quotes (id TEXT NOT NULL PRIMARY KEY, base TEXT NOT NULL, counter TEXT NOT NULL, day TEXT NOT NULL, rate TEXT NOT NULL)")
    db.execSQL("CREATE TABLE IF NOT EXISTS quick_entries (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, accountId TEXT NOT NULL, kind TEXT NOT NULL, minor INTEGER NOT NULL, category TEXT NOT NULL)")
    db.execSQL("CREATE TABLE IF NOT EXISTS expense_splits (id TEXT NOT NULL PRIMARY KEY, entryId TEXT NOT NULL, category TEXT NOT NULL, minor INTEGER NOT NULL)")
    db.execSQL("CREATE INDEX IF NOT EXISTS index_expense_splits_entryId ON expense_splits(entryId)")
    db.execSQL("CREATE TABLE IF NOT EXISTS entry_revisions (id TEXT NOT NULL PRIMARY KEY, entryId TEXT NOT NULL, previous TEXT NOT NULL, date INTEGER NOT NULL, action TEXT NOT NULL)")
    db.execSQL("CREATE INDEX IF NOT EXISTS index_entry_revisions_entryId ON entry_revisions(entryId)")
    db.execSQL("CREATE TABLE IF NOT EXISTS bank_senders (id TEXT NOT NULL PRIMARY KEY, address TEXT NOT NULL, accountId TEXT, suffix TEXT, auto INTEGER NOT NULL)")
    db.execSQL("CREATE TABLE IF NOT EXISTS bank_events (id TEXT NOT NULL PRIMARY KEY, sender TEXT NOT NULL, body TEXT, received INTEGER NOT NULL, status TEXT NOT NULL, reason TEXT NOT NULL, entryId TEXT, referenceKey TEXT)")
    db.execSQL("CREATE INDEX IF NOT EXISTS index_bank_events_received ON bank_events(received)")
    db.execSQL("CREATE INDEX IF NOT EXISTS index_bank_events_referenceKey ON bank_events(referenceKey)")
    db.execSQL("CREATE TABLE IF NOT EXISTS bank_templates (id TEXT NOT NULL PRIMARY KEY, sender TEXT NOT NULL, category TEXT NOT NULL, auto INTEGER NOT NULL)")
   }
  }
  val MIGRATION_2_3=object:Migration(2,3){
   override fun migrate(db:SupportSQLiteDatabase){
    db.execSQL("ALTER TABLE finance_categories ADD COLUMN color TEXT NOT NULL DEFAULT ''")
    db.execSQL("CREATE TABLE receipts (id TEXT NOT NULL PRIMARY KEY, entryId TEXT NOT NULL, `key` TEXT NOT NULL, encrypted TEXT NOT NULL)")
    db.execSQL("CREATE INDEX index_receipts_entryId ON receipts(entryId)")
    db.execSQL("CREATE TABLE plan_items (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, kind TEXT NOT NULL, accountId TEXT NOT NULL, otherId TEXT, minor INTEGER NOT NULL, due TEXT NOT NULL, category TEXT NOT NULL, allocated INTEGER NOT NULL)")
    db.execSQL("CREATE TABLE plan_payments (id TEXT NOT NULL PRIMARY KEY, planId TEXT NOT NULL, entryId TEXT NOT NULL)")
    db.execSQL("CREATE INDEX index_plan_payments_planId ON plan_payments(planId)")
    db.execSQL("CREATE UNIQUE INDEX index_plan_payments_entryId ON plan_payments(entryId)")
    db.execSQL("CREATE TABLE budget_policies (id TEXT NOT NULL PRIMARY KEY, startDay INTEGER NOT NULL, rollover INTEGER NOT NULL, warning INTEGER NOT NULL, effective TEXT NOT NULL)")
   }
  }
  val MIGRATION_3_4=object:Migration(3,4){
   override fun migrate(db:SupportSQLiteDatabase){
    db.execSQL("ALTER TABLE bank_senders ADD COLUMN channel TEXT NOT NULL DEFAULT 'SMS'")
    db.execSQL("ALTER TABLE bank_senders ADD COLUMN packageName TEXT")
    db.execSQL("ALTER TABLE bank_senders ADD COLUMN signerSha256 TEXT")
    db.execSQL("ALTER TABLE bank_senders ADD COLUMN approvedAt INTEGER NOT NULL DEFAULT 0")
    db.execSQL("ALTER TABLE bank_senders ADD COLUMN enabled INTEGER NOT NULL DEFAULT 1")
    db.execSQL("ALTER TABLE bank_events ADD COLUMN channel TEXT NOT NULL DEFAULT 'SMS'")
    db.execSQL("ALTER TABLE bank_events ADD COLUMN deliveryKey TEXT")
    db.execSQL("CREATE UNIQUE INDEX index_bank_events_channel_deliveryKey ON bank_events(channel,deliveryKey)")
    db.execSQL("ALTER TABLE bank_events ADD COLUMN bodyHmac TEXT")
    db.execSQL("ALTER TABLE bank_events ADD COLUMN hmacKeyId TEXT")
    db.execSQL("CREATE INDEX index_bank_events_hmacKeyId_bodyHmac ON bank_events(hmacKeyId,bodyHmac)")
    db.execSQL("ALTER TABLE bank_events ADD COLUMN patternKey TEXT")
    db.execSQL("ALTER TABLE bank_events ADD COLUMN merchantKey TEXT")
    db.execSQL("ALTER TABLE bank_templates ADD COLUMN blocked INTEGER NOT NULL DEFAULT 0")
    db.execSQL("ALTER TABLE bank_templates ADD COLUMN feeMode TEXT")
    db.execSQL("CREATE TABLE dedup_keys (id TEXT NOT NULL PRIMARY KEY, secret TEXT NOT NULL)")
   }
  }
  val MIGRATION_4_5=object:Migration(4,5){
   override fun migrate(db:SupportSQLiteDatabase){db.execSQL("ALTER TABLE accounts ADD COLUMN startAt INTEGER NOT NULL DEFAULT 0")}
  }
  val MIGRATION_5_6=object:Migration(5,6){override fun migrate(db:SupportSQLiteDatabase){db.execSQL("ALTER TABLE entries ADD COLUMN personKey TEXT NOT NULL DEFAULT ''");db.execSQL("ALTER TABLE entries ADD COLUMN personName TEXT NOT NULL DEFAULT ''")}}
  fun open(context:Context,password:ByteArray,name:String="mali.db"):MaliDatabase{
   System.loadLibrary("sqlcipher")
   return Room.databaseBuilder(context.applicationContext,MaliDatabase::class.java,name).openHelperFactory(SupportOpenHelperFactory(password.copyOf())).addMigrations(MIGRATION_1_2,MIGRATION_2_3,MIGRATION_3_4,MIGRATION_4_5,MIGRATION_5_6).build()
  }
 }
}
class JournalRepository(private val db:MaliDatabase){
 private val dao=db.dao()
 private suspend fun read()=Snapshot(dao.accounts(),dao.entries(),dao.budgets(),dao.rules(),dao.senders(),dao.sms(),dao.templates(),dao.categories(),dao.rates(),dao.quick(),dao.splits(),dao.revisions(),dao.plans(),dao.planPayments(),dao.budgetPolicies(),dao.receipts(),dao.dedupKeys())
 suspend fun snapshot()=db.withTransaction{read()}
 suspend fun bankSnapshot()=db.withTransaction{Snapshot(accounts=dao.accounts(),entries=dao.entries(),rules=dao.rules(),senders=dao.senders(),sms=dao.sms(),templates=dao.templates(),dedupKeys=dao.dedupKeys())}
 suspend fun addAccount(a:Account,opening:Entry?)=db.withTransaction{
  require(a.id.isNotBlank()&&!a.id.startsWith("@")&&a.name.isNotBlank()&&a.name.length<=100&&a.startAt>=0);Currency.valueOf(a.currency)
  val s=read();validateTotals(s.accounts+a,s.entries+listOfNotNull(opening))
  dao.insertAccount(a)
  if(opening!=null){require(opening.accountId==a.id&&opening.currency==a.currency&&opening.kind==Kind.OPENING.name&&opening.date>=a.startAt);opening.journal();dao.insertEntry(opening)}
 }
 suspend fun post(e:Entry):Boolean=db.withTransaction{
  val s=read()
  if(e.source!=null&&s.entries.any{it.source==e.source})return@withTransaction false
  require(e.kind !in setOf("INTERNAL_TRANSFER_OUT","INTERNAL_TRANSFER_IN")){"Paired transfers require atomic linking"}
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
  // Text redaction is monotonic; financial changes must agree or explicitly conflict.
  val combinedEntries=combine(old.entries,s.entries){it.id}
  val combinedKeys=combine(old.dedupKeys,s.dedupKeys){it.id}
  val events=old.sms.associateBy{it.id}.toMutableMap()
  s.sms.forEach{incoming->
   val previous=events[incoming.id]
   if(previous==null)events[incoming.id]=incoming
   else{
    require(previous.sender==incoming.sender&&previous.received==incoming.received&&previous.channel==incoming.channel){"Backup event identity conflict"}
    require(previous.body==null||incoming.body==null||previous.body==incoming.body){"Backup body conflict"}
    require(previous.deliveryKey==null||incoming.deliveryKey==null||previous.deliveryKey==incoming.deliveryKey){"Backup delivery conflict"}
    val final=when{
     previous.status==incoming.status&&previous.entryId==incoming.entryId&&previous.referenceKey==incoming.referenceKey&&previous.reason==incoming.reason->previous
     previous.status=="REVIEW"&&incoming.status in setOf("POSTED","IGNORED","DUPLICATE")->incoming
     incoming.status=="REVIEW"&&previous.status in setOf("POSTED","IGNORED","DUPLICATE")->previous
     else->error("Backup event financial state conflict")
    }
    require(final.entryId==null||combinedEntries.any{it.id==final.entryId}){"Backup evidence missing entry"}
    val digest=if(final.bodyHmac!=null)final else if(previous.bodyHmac!=null)previous else incoming
    events[incoming.id]=final.copy(body=if(previous.body==null||incoming.body==null)null else final.body,deliveryKey=previous.deliveryKey?:incoming.deliveryKey,bodyHmac=digest.bodyHmac,hmacKeyId=digest.hmacKeyId,patternKey=previous.patternKey?:incoming.patternKey,merchantKey=previous.merchantKey?:incoming.merchantKey)
   }
  }
  replace(Snapshot(combine(old.accounts,s.accounts){it.id},combinedEntries,combine(old.budgets,s.budgets){it.id},combine(old.rules,s.rules){it.id},combine(old.senders,s.senders){it.id},events.values.toList(),combine(old.templates,s.templates){it.id},combine(old.categories,s.categories){it.id},combine(old.rates,s.rates){it.id},combine(old.quick,s.quick){it.id},combine(old.splits,s.splits){it.id},combine(old.revisions,s.revisions){it.id},combine(old.plans,s.plans){it.id},combine(old.planPayments,s.planPayments){it.id},combine(old.budgetPolicies,s.budgetPolicies){it.id},combine(old.receipts,s.receipts){it.id},combinedKeys))
 }
 suspend fun replace(s:Snapshot)=db.withTransaction{
  validateSnapshot(s)
  dao.clearEntries();dao.clearAccounts();dao.clearBudgets();dao.clearRules();dao.clearSenders();dao.clearSms();dao.clearTemplates();dao.clearCategories();dao.clearRates();dao.clearQuick();dao.clearSplits();dao.clearRevisions();dao.clearPlanPayments();dao.clearPlans();dao.clearBudgetPolicies();dao.clearReceipts();dao.clearDedupKeys()
  s.accounts.forEach{dao.insertAccount(it)};s.entries.forEach{dao.insertEntry(it)};s.budgets.forEach{dao.putBudget(it)};s.rules.forEach{dao.putRule(it)};s.senders.forEach{dao.putSender(it)};s.sms.forEach{check(dao.insertSms(it)!=-1L)};s.templates.forEach{dao.putTemplate(it)};s.categories.forEach{dao.putCategory(it)};s.rates.forEach{dao.putRate(it)};s.quick.forEach{dao.putQuick(it)};s.splits.forEach{dao.insertSplit(it)};s.revisions.forEach{dao.insertRevision(it)};s.plans.forEach{dao.putPlan(it)};s.planPayments.forEach{dao.putPlanPayment(it)};s.budgetPolicies.forEach{dao.putBudgetPolicy(it)};s.receipts.forEach{dao.putReceipt(it)};s.dedupKeys.forEach{dao.insertDedupKey(it)}
 }
 companion object{
  fun validateEntry(e:Entry,accounts:List<Account>){
   require(e.title.length in 1..150 && e.category.length<=100 && e.date>=0)
   require((e.personKey.isEmpty()&&e.personName.isEmpty())||(e.personKey.matches(Regex("[a-f0-9]{64}"))&&e.personName.length in 1..100))
   val a=accounts.single{it.id==e.accountId};require(a.currency==e.currency&&e.date>=a.startAt)
   if(e.kind==Kind.TRANSFER.name){val b=accounts.single{it.id==e.otherId};require(b.currency==e.currency&&e.date>=b.startAt)}else require(e.otherId==null)
   e.journal()
  }
  fun validateBudget(b:Budget){require(b.minor>0&&b.category.length in 1..100);Currency.valueOf(b.currency)}
  fun validateTotals(accounts:List<Account>,entries:List<Entry>){
   val js=entries.filter{it.deletedAt==null}.map{it.journal()}
   accounts.forEach{a->val b=Ledger.balance(a.id,Currency.valueOf(a.currency),js);if(a.id.startsWith("person-debt:")){require(a.type=="DEBT");require(if(a.id.endsWith(":R"))b.minor>=0L else a.id.endsWith(":P")&&b.minor<=0L)}}
   Currency.entries.forEach{c->listOf(Kind.INCOME,Kind.EXPENSE,Kind.UNCLASSIFIED_IN,Kind.UNCLASSIFIED_OUT,Kind.BALANCE_ADJUSTMENT).forEach{Ledger.total(it,c,js)}}
   Currency.entries.forEach{c->accounts.filter{it.currency==c.name}.fold(Money(c,0)){sum,a->sum+Ledger.balance(a.id,c,js)}}
  }
  fun validateSnapshot(s:Snapshot){
   require(s.accounts.size<=1000&&s.entries.size<=50000&&s.budgets.size<=1000&&s.rules.size<=1000)
   require(s.accounts.map{it.id}.distinct().size==s.accounts.size&&s.entries.map{it.id}.distinct().size==s.entries.size&&s.entries.mapNotNull{it.source}.let{it.size==it.distinct().size})
   s.accounts.forEach{require(it.id.isNotBlank()&&!it.id.startsWith("@")&&it.name.length in 1..100&&it.startAt>=0);Currency.valueOf(it.currency)}
   s.entries.forEach{validateEntry(it,s.accounts)};s.budgets.forEach(::validateBudget);s.rules.forEach{require(it.id.matches(Regex("[a-f0-9]{64}")))}
   require(s.senders.size<=1000&&s.sms.size<=50000&&s.templates.size<=10000)
   require(s.senders.map{it.id}.distinct().size==s.senders.size&&s.sms.map{it.id}.distinct().size==s.sms.size&&s.templates.map{it.id}.distinct().size==s.templates.size)
   s.senders.forEach{require(it.id.length in 1..100&&it.address.length in 1..100&&(it.accountId==null||s.accounts.any{a->a.id==it.accountId}));require(it.channel in setOf("SMS","NOTIFICATION")&&it.approvedAt>=0);if(it.channel=="NOTIFICATION")require(it.packageName?.length in 1..250&&it.signerSha256?.matches(Regex("[a-f0-9]{64}(,[a-f0-9]{64})*"))==true&&it.accountId!=null)}
   s.sms.forEach{require(it.id.matches(Regex("[a-f0-9]{64}"))&&it.sender.length in 1..100&&it.received>=0&&(it.body?.length?:0)<=4096&&it.status in setOf("REVIEW","POSTED","IGNORED","DUPLICATE")&&(it.entryId==null||s.entries.any{e->e.id==it.entryId}))}
   require(s.dedupKeys.size<=128&&s.dedupKeys.map{it.id}.distinct().size==s.dedupKeys.size&&s.dedupKeys.all{it.id.length in 1..64&&it.secret.matches(Regex("[a-f0-9]{64}"))})
   require(s.sms.all{(it.bodyHmac==null&&it.hmacKeyId==null)||(it.bodyHmac?.matches(Regex("[a-f0-9]{64}"))==true&&s.dedupKeys.any{k->k.id==it.hmacKeyId})})
   require(s.sms.all{it.channel in setOf("SMS","NOTIFICATION")&&(it.deliveryKey==null||it.deliveryKey.matches(Regex("[a-f0-9]{64}")))})
   require(s.sms.mapNotNull{it.deliveryKey?.let{key->it.channel to key}}.let{it.size==it.distinct().size})
   s.templates.forEach{require(it.id.matches(Regex("[a-f0-9]{64}"))&&it.category.length<=100&&it.sender.length in 1..100)}
   LedgerExtras.validate(s)
   Planning.validate(s)
   ReceiptCrypto.validate(s)
   validateTotals(s.accounts,s.entries)
  }
 }
}
