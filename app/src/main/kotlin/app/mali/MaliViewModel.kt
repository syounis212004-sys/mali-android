package app.mali
import android.app.Application
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.mali.data.*
import app.mali.ledger.Kind
import app.mali.money.*
import app.mali.security.SealedFile
import app.mali.sms.*
import java.time.*
import java.util.UUID
import kotlinx.coroutines.*
class MaliViewModel(app:Application):AndroidViewModel(app){
 private val prefs=app.getSharedPreferences("display",0)
 private val vault=Vault(app)
 private var db:MaliDatabase?=null
 private var repo:JournalRepository?=null
 private var lockAfterWork=false
 var configured by mutableStateOf(vault.configured());private set
 var locked by mutableStateOf(true);private set
 var busy by mutableStateOf(false);private set
 var snapshot by mutableStateOf(Snapshot());private set
 var hidden by mutableStateOf(prefs.getBoolean("hidden",true));private set
 var arabic by mutableStateOf(prefs.getBoolean("arabic",true));private set
 var theme by mutableStateOf(prefs.getString("theme","system")?:"system");private set
 var palette by mutableStateOf(prefs.getString("palette","emerald")?:"emerald");private set
 var message by mutableStateOf("");private set
 var labResult by mutableStateOf<ParseResult?>(null);private set
 var labHistory by mutableStateOf<List<ParseResult.Candidate>>(emptyList());private set
 private var labKeys=mutableSetOf<String>()
 private var labSender=""
 private var labBody=""
 var restorePreview by mutableStateOf<Snapshot?>(null);private set
 fun t(ar:String,en:String)=if(arabic)ar else en
 fun amount(m:Money)=if(hidden)"••••••" else m.format()
 fun toggleHidden(){hidden=!hidden;prefs.edit().putBoolean("hidden",hidden).apply()}
 fun setLanguage(){arabic=!arabic;prefs.edit().putBoolean("arabic",arabic).apply()}
 fun changeTheme(v:String){theme=v;prefs.edit().putString("theme",v).apply()}
 fun changePalette(v:String){palette=v;prefs.edit().putString("palette",v).apply()}
 fun clearMessage(){message=""}
 private fun id()=UUID.randomUUID().toString()
 private fun perform(block:suspend ()->Unit){
  if(busy)return
  busy=true;message=""
  viewModelScope.launch{
   try{block()}catch(e:CancellationException){throw e}catch(_:Exception){message=t("تعذر إكمال العملية. تحقق من البيانات أو كلمة المرور.","Operation failed. Check input or password.")}
   finally{busy=false;if(lockAfterWork){lockAfterWork=false;lock()}}
  }
 }
 fun unlock(pin:String,confirm:String=""){
  if(busy)return
  if(!configured&&pin!=confirm){message=t("الرمزان غير متطابقين","PINs do not match");return}
  if(vault.waitSeconds()>0){message=t("انتظر قبل المحاولة مجددًا","Wait before retrying");return}
  perform{
   val opened=withContext(Dispatchers.IO){
    val chars=pin.toCharArray()
    val raw=try{if(vault.configured())vault.unlock(chars) else vault.setup(chars)}finally{chars.fill('\u0000')}
    var database:MaliDatabase?=null
    try{
     val d=MaliDatabase.open(getApplication(),raw);database=d
     val r=JournalRepository(d);Triple(d,r,r.snapshot())
    }catch(e:Exception){database?.close();throw e}finally{raw.fill(0)}
   }
   db=opened.first;repo=opened.second;snapshot=opened.third;configured=true;locked=false
  }
 }
 fun lock(){
  if(busy){lockAfterWork=true;return}
  locked=true;snapshot=Snapshot();labHistory=emptyList();labResult=null;labKeys.clear();labBody="";labSender="";restorePreview=null;message=""
  db?.close();db=null;repo=null;configured=vault.configured()
 }
 private suspend fun refresh(){snapshot=withContext(Dispatchers.IO){checkNotNull(repo).snapshot()}}
 fun addAccount(name:String,currency:Currency,type:String,opening:String){
  if(locked)return
  perform{
   val a=Account(id(),name.trim(),currency.name,type)
   val value=Money.parse(opening.ifBlank{"0"},currency)
   val e=if(value.minor==0L)null else Entry(id(),a.id,null,Kind.OPENING.name,currency.name,value.minor,t("رصيد افتتاحي","Opening balance"),"",System.currentTimeMillis())
   withContext(Dispatchers.IO){checkNotNull(repo).addAccount(a,e)};refresh()
  }
 }
 fun addEntry(account:Account,other:Account?,kind:Kind,value:String,title:String,category:String){
  if(locked)return
  perform{
   val money=Money.parse(value,Currency.valueOf(account.currency));require(money.minor>0)
   val e=Entry(id(),account.id,other?.id,kind.name,account.currency,money.minor,title.trim(),category.trim(),System.currentTimeMillis())
   withContext(Dispatchers.IO){checkNotNull(repo).post(e)};refresh()
  }
 }
 fun addBudget(category:String,c:Currency,limit:String){
  if(locked)return
  perform{
   val b=Budget(c.name+":"+category.trim(),category.trim(),c.name,Money.parse(limit,c).minor)
   withContext(Dispatchers.IO){checkNotNull(repo).budget(b)};refresh()
  }
 }
 fun monthEntries()=snapshot.entries.filter{Instant.ofEpochMilli(it.date).atZone(ZoneId.systemDefault()).toLocalDate().let{YearMonth.from(it)==YearMonth.now()}}
 fun monthlyTotal(kind:Kind,c:Currency)=app.mali.ledger.Ledger.total(kind,c,monthEntries().map{it.journal()})
 fun budgetSpent(b:Budget)=app.mali.ledger.Ledger.total(Kind.EXPENSE,Currency.valueOf(b.currency),monthEntries().filter{b.category=="*"||it.category==b.category}.map{it.journal()})
 fun parseDemo(sender:String,allowed:String,body:String){
  if(locked)return
  labSender=sender;labBody=body
  labResult=SmsParser(allowed.split(",").map{it.trim()}.filter{it.isNotBlank()}.toSet(),snapshot.rules.map{it.id}.toSet()).parse(sender,body)
 }
 fun confirmDemo(){
  val c=labResult as? ParseResult.Candidate?:return
  val k=SmsParser.eventKey(labSender,labBody)
  if(labKeys.add(k)){labHistory=listOf(c)+labHistory;message=t("سُجلت حركة تجريبية فقط","Demo transaction recorded only")}else message=t("هذه الرسالة التجريبية سُجلت بالفعل","This demo message was already recorded")
  labResult=null;labBody="";labSender=""
 }
 fun ignoreDemo(){
  if(locked||labBody.isBlank()||labResult is ParseResult.Ignored)return
  val rule=IgnoreRule(SmsParser.ruleKey(labSender,labBody),t("نمط رسالة تجريبية","Synthetic SMS pattern"))
  perform{withContext(Dispatchers.IO){checkNotNull(repo).rule(rule)};refresh();labResult=ParseResult.Ignored;labBody=""}
 }
 fun removeRule(r:IgnoreRule){perform{withContext(Dispatchers.IO){checkNotNull(repo).removeRule(r.id)};refresh()}}
 fun export(uri:Uri,password:String){
  if(locked)return
  perform{
   withContext(Dispatchers.IO){
    val chars=password.toCharArray();val raw=BackupCodec.encode(checkNotNull(repo).snapshot())
    val encrypted=try{SealedFile.encrypt(raw,chars)}finally{chars.fill('\u0000');raw.fill(0)}
    val resolver=getApplication<Application>().contentResolver
    checkNotNull(resolver.openOutputStream(uri,"wt")).use{it.write(encrypted)}
   };message=t("تم تصدير النسخة المشفرة","Encrypted backup exported")
  }
 }
 fun import(uri:Uri,password:String){
  if(locked)return
  perform{
   restorePreview=withContext(Dispatchers.IO){
    val resolver=getApplication<Application>().contentResolver
    val bytes=checkNotNull(resolver.openInputStream(uri)).use{stream->
     val output=java.io.ByteArrayOutputStream();val buffer=ByteArray(8192);var total=0
     while(true){val n=stream.read(buffer);if(n<0)break;total+=n;require(total<=SealedFile.maxPlain+49);output.write(buffer,0,n)};output.toByteArray()
    }
    val chars=password.toCharArray();val raw=try{SealedFile.decrypt(bytes,chars)}finally{chars.fill('\u0000')}
    try{BackupCodec.decode(raw)}finally{raw.fill(0)}
   }
  }
 }
 fun dismissRestore(){restorePreview=null}
 fun restore(){
  val preview=restorePreview?:return
  perform{withContext(Dispatchers.IO){checkNotNull(repo).replace(preview)};restorePreview=null;refresh();message=t("تمت الاستعادة","Backup restored")}
 }
 override fun onCleared(){db?.close();super.onCleared()}
}
