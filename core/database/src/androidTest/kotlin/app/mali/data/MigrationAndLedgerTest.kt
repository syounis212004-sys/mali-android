package app.mali.data
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import app.mali.money.*
import app.mali.ledger.Kind
@RunWith(AndroidJUnit4::class)
class MigrationAndLedgerTest{
 @Test fun encryptedV1MigratesWithoutLosingData()=runBlocking{
  val ctx=InstrumentationRegistry.getInstrumentation().targetContext
  val name="test-migration-"+System.nanoTime()+".db";val key=ByteArray(32){(it+1).toByte()}
  System.loadLibrary("sqlcipher")
  val config=SupportSQLiteOpenHelper.Configuration.builder(ctx).name(name).callback(object:SupportSQLiteOpenHelper.Callback(1){
   override fun onCreate(db:SupportSQLiteDatabase){
    db.execSQL("CREATE TABLE accounts (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, currency TEXT NOT NULL, type TEXT NOT NULL)")
    db.execSQL("CREATE TABLE entries (id TEXT NOT NULL PRIMARY KEY, accountId TEXT NOT NULL, otherId TEXT, kind TEXT NOT NULL, currency TEXT NOT NULL, minor INTEGER NOT NULL, title TEXT NOT NULL, category TEXT NOT NULL, date INTEGER NOT NULL, source TEXT)")
    db.execSQL("CREATE UNIQUE INDEX index_entries_source ON entries(source)")
    db.execSQL("CREATE INDEX index_entries_accountId ON entries(accountId)")
    db.execSQL("CREATE INDEX index_entries_date ON entries(date)")
    db.execSQL("CREATE TABLE budgets (id TEXT NOT NULL PRIMARY KEY, category TEXT NOT NULL, currency TEXT NOT NULL, minor INTEGER NOT NULL)")
    db.execSQL("CREATE TABLE rules (id TEXT NOT NULL PRIMARY KEY, label TEXT NOT NULL)")
    db.execSQL("INSERT INTO accounts VALUES ('a','Synthetic','ILS','BANK')")
    db.execSQL("INSERT INTO entries VALUES ('opening','a',NULL,'OPENING','ILS',10000,'Opening','',1,NULL)")
   }
   override fun onUpgrade(db:SupportSQLiteDatabase,oldVersion:Int,newVersion:Int)=error("Unexpected old upgrade")
  }).build()
  SupportOpenHelperFactory(key.copyOf()).create(config).use{it.writableDatabase}
  val db=MaliDatabase.open(ctx,key,name)
  try{val s=JournalRepository(db).snapshot();assertEquals(10000L,s.balance(s.accounts.single()).minor);assertTrue(s.sms.isEmpty());assertEquals("",s.entries.single().notes)}finally{db.close();ctx.deleteDatabase(name)}
 }
 @Test fun transferRefundAndMergeAreAtomic()=runBlocking{
  val ctx=InstrumentationRegistry.getInstrumentation().targetContext
  val name="test-ledger-"+System.nanoTime()+".db";val db=MaliDatabase.open(ctx,ByteArray(32){(it+4).toByte()},name)
  try{
   val repo=JournalRepository(db);val extra=LedgerExtras(db);val a=Account("a","Synthetic","ILS","BANK");val b=Account("b","Synthetic USD","USD","BANK")
   repo.addAccount(a,Entry("opening","a",null,"OPENING","ILS",10000,"Opening","",1));repo.addAccount(b,null)
   extra.transfer(a,b,Money(Currency.ILS,4000),Money(Currency.USD,1000),Money(Currency.ILS,100),"FX")
   var s=repo.snapshot();assertEquals(5900L,s.balance(a).minor);assertEquals(1000L,s.balance(b).minor);LedgerExtras.validate(s)
   repo.post(Entry("expense","a",null,"EXPENSE","ILS",1000,"Synthetic purchase","Food",2))
   extra.refund("expense",Money(Currency.ILS,250),"Refund")
   s=repo.snapshot();assertTrue(runCatching{extra.refund("expense",Money(Currency.ILS,800),"Bad refund")}.isFailure);assertEquals(s,repo.snapshot())
   repo.merge(s);assertEquals(s.entries.toSet(),repo.snapshot().entries.toSet())
   assertTrue(runCatching{repo.merge(s.copy(accounts=listOf(a.copy(name="Conflict"),b)))}.isFailure)
   assertEquals(s.accounts.toSet(),repo.snapshot().accounts.toSet())
  }finally{db.close();ctx.deleteDatabase(name)}
 }
 @Test fun bankPostingIsIdempotentAndReferenceConflictRetained()=runBlocking{
  val ctx=InstrumentationRegistry.getInstrumentation().targetContext;val name="test-bank-"+System.nanoTime()+".db";val db=MaliDatabase.open(ctx,ByteArray(32){7},name)
  try{
   val repo=JournalRepository(db);val bank=BankRepository(db);repo.addAccount(Account("a","Synthetic","ILS","BANK"),null)
   val id="a".repeat(64);val second="b".repeat(64)
   bank.capture(BankEvent(id,"DEMO","Purchase ILS 10",1));assertFalse(bank.capture(BankEvent(id,"DEMO","Purchase ILS 10",1)))
   val e=Entry("e","a",null,"EXPENSE","ILS",1000,"Synthetic","Food",1,id)
   assertTrue(bank.confirm(id,e,null,"ref",emptyList()));assertFalse(bank.confirm(id,e,null,"ref",emptyList()))
   bank.capture(BankEvent(second,"DEMO","Purchase ILS 20",2))
   assertFalse(bank.confirm(second,e.copy(id="e2",minor=2000,source=second),null,"ref",emptyList()))
   val s=repo.snapshot();assertEquals(1,s.entries.size);assertEquals("REVIEW",s.sms.single{it.id==second}.status);assertEquals("reference conflict",s.sms.single{it.id==second}.reason)
  }finally{db.close();ctx.deleteDatabase(name)}
 }

 @Test fun correctionAndFinalErasePreserveSmsIdentity()=runBlocking{
  val ctx=InstrumentationRegistry.getInstrumentation().targetContext;val name="test-correction-"+System.nanoTime()+".db";val db=MaliDatabase.open(ctx,ByteArray(32){8},name)
  try{
   val repo=JournalRepository(db);val bank=BankRepository(db);val extras=LedgerExtras(db)
   repo.addAccount(Account("a","Synthetic","ILS","BANK"),null)
   val id="c".repeat(64);val event=BankEvent(id,"DEMO","Purchase ILS 10",1)
   bank.capture(event);bank.confirm(id,Entry("e","a",null,"EXPENSE","ILS",1000,"Synthetic","Food",1,id),null,"ref",emptyList())
   extras.edit("e","Corrected",1100,"Food","");assertEquals(1100L,repo.snapshot().entries.single().minor)
   extras.undo("e");assertEquals(1000L,repo.snapshot().entries.single().minor)
   extras.trash("e");assertTrue(repo.snapshot().activeEntries.isEmpty());extras.restore("e");assertEquals(1,repo.snapshot().activeEntries.size)
   extras.trash("e");extras.erase("e");val s=repo.snapshot();assertTrue(s.entries.isEmpty());assertNull(s.sms.single().entryId);assertEquals("ref",s.sms.single().referenceKey);assertFalse(bank.capture(event));JournalRepository.validateSnapshot(s)
  }finally{db.close();ctx.deleteDatabase(name)}
 }
}
