package app.mali.data
import android.content.Context
import androidx.room.*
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
data class Snapshot(val accounts:List<Account> = emptyList(),val entries:List<Entry> = emptyList(),val budgets:List<Budget> = emptyList(),val rules:List<IgnoreRule> = emptyList()){
 fun balance(a:Account)=Ledger.balance(a.id,Currency.valueOf(a.currency),entries.map{it.journal()})
}
@Dao
interface MaliDao{
 @Query("SELECT * FROM accounts ORDER BY name") suspend fun accounts():List<Account>
 @Query("SELECT * FROM entries ORDER BY date DESC,id DESC") suspend fun entries():List<Entry>
 @Query("SELECT * FROM budgets ORDER BY category") suspend fun budgets():List<Budget>
 @Query("SELECT * FROM rules") suspend fun rules():List<IgnoreRule>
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
@Database(entities=[Account::class,Entry::class,Budget::class,IgnoreRule::class],version=1,exportSchema=true)
abstract class MaliDatabase:RoomDatabase(){
 abstract fun dao():MaliDao
 companion object{
  fun open(context:Context,password:ByteArray,name:String="mali.db"):MaliDatabase{
   System.loadLibrary("sqlcipher")
   return Room.databaseBuilder(context.applicationContext,MaliDatabase::class.java,name).openHelperFactory(SupportOpenHelperFactory(password.copyOf())).build()
  }
 }
}
class JournalRepository(private val db:MaliDatabase){
 private val dao=db.dao()
 private suspend fun read()=Snapshot(dao.accounts(),dao.entries(),dao.budgets(),dao.rules())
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
 suspend fun replace(s:Snapshot)=db.withTransaction{
  validateSnapshot(s)
  dao.clearEntries();dao.clearAccounts();dao.clearBudgets();dao.clearRules()
  s.accounts.forEach{dao.insertAccount(it)};s.entries.forEach{dao.insertEntry(it)};s.budgets.forEach{dao.putBudget(it)};s.rules.forEach{dao.putRule(it)}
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
   validateTotals(s.accounts,s.entries)
  }
 }
}
