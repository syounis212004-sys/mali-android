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
 private val inbox=BankInbox(app)
 var templatePackVersion by mutableStateOf(runCatching{TemplatePacks.load(app).also(BankParsing::activate).version}.getOrDefault(0L));private set
 var biometricEnabled by mutableStateOf(BiometricVault(app).configured());private set
 var recoveryReady by mutableStateOf(vault.hasRecovery());private set
 var recoveryToken by mutableStateOf<String?>(null);private set
 var lockDelaySeconds by mutableStateOf(prefs.getInt("lockDelay",0));private set
 var screenshotsAllowed by mutableStateOf(prefs.getBoolean("screenshots",false));private set
 var trashDays by mutableStateOf(prefs.getInt("trashDays",30));private set
 var smsNotices by mutableStateOf(prefs.getBoolean("smsNotices",false));private set
 var publicNotices by mutableStateOf(prefs.getBoolean("publicNotices",false));private set
 var reviewNotices by mutableStateOf(prefs.getBoolean("reviewNotices",true));private set
 var budgetNotices by mutableStateOf(prefs.getBoolean("budgetNotices",false));private set
 var debtNotices by mutableStateOf(prefs.getBoolean("debtNotices",false));private set
 private var inboxKey:java.security.PrivateKey?=null
 private var restoreSettings:org.json.JSONObject?=null
 var backupReminderDays by mutableStateOf(prefs.getInt("backupReminderDays",0));private set
 var smsEnabled by mutableStateOf(prefs.getBoolean("smsEnabled",false));private set
 var availableSenders by mutableStateOf<List<String>>(emptyList());private set
 var importPreview by mutableStateOf<SmsImport.Batch?>(null);private set
 var smsIssue by mutableStateOf("");private set
 var importProgress by mutableStateOf<Pair<Int,Int>?>(null);private set
 private val stopImport=java.util.concurrent.atomic.AtomicBoolean(false)
 var importScanning by mutableStateOf(false);private set
 fun stopImportWork(){stopImport.set(true)}
 var importResult by mutableStateOf("");private set
 fun clearSmsIssue(){smsIssue=""}
 private fun smsFailure(e:Exception):String=when(e){
  is SecurityException->t("النظام يمنع قراءة الرسائل. تحقق من إذن SMS والإعدادات المقيّدة.","Android denied SMS access. Check SMS permission and restricted settings.")
  is java.time.format.DateTimeParseException->t("التاريخ غير صحيح. اختر فترة أو تاريخًا صالحًا.","Invalid date. Choose a valid date or period.")
  is IllegalArgumentException->t("تعذر قبول طلب قراءة الرسائل. جرّب فترة أقصر وتحقق من الإذن.","SMS query was rejected. Try a shorter period and check permission.")
  is android.database.sqlite.SQLiteException->t("تعذر قراءة قاعدة الرسائل أو حفظها محليًا. أعد المحاولة بفترة أقصر.","Could not read or save SMS locally. Retry with a shorter period.")
  else->t("تعذر الوصول إلى صندوق الرسائل أو حفظ الدفعة. أعد فتح التطبيق وحاول مجددًا.","Unable to access inbox or save batch. Reopen the app and retry.")
 }
 private suspend fun smsWork(block:suspend ()->Unit){
  smsIssue="";try{block()}catch(e:CancellationException){throw e}catch(e:Exception){smsIssue=smsFailure(e)}
 }
 var retentionDays by mutableStateOf(prefs.getInt("retentionDays",90));private set
 private var db:MaliDatabase?=null
 private var repo:JournalRepository?=null
 private var lockAfterWork=false
 private var pendingInboxDrain=false
 var configured by mutableStateOf(vault.configured());private set
 var locked by mutableStateOf(true);private set
 var busy by mutableStateOf(false);private set
 var snapshot by mutableStateOf(Snapshot());private set
 var hidden by mutableStateOf(prefs.getBoolean("hidden",true));private set
 var arabic by mutableStateOf(prefs.getBoolean("arabic",true));private set
 var theme by mutableStateOf(prefs.getString("theme","system")?:"system");private set
 var palette by mutableStateOf(prefs.getString("palette","emerald")?:"emerald");private set
 var compact by mutableStateOf(prefs.getBoolean("compact",false));private set
 var arabicDigits by mutableStateOf(prefs.getBoolean("arabicDigits",false));private set
 var accountCards by mutableStateOf(prefs.getBoolean("accountCards",true));private set
 var reduceMotion by mutableStateOf(prefs.getBoolean("reduceMotion",false));private set
 var haptics by mutableStateOf(prefs.getBoolean("haptics",false));private set
 var fontStyle by mutableStateOf(prefs.getString("fontStyle","sans")?:"sans");private set
 var onboardingDone by mutableStateOf(prefs.getBoolean("onboardingDone",false));private set
 fun finishOnboarding(){onboardingDone=true;prefs.edit().putBoolean("onboardingDone",true).apply()}
 var currencyCode by mutableStateOf(prefs.getBoolean("currencyCode",false));private set
 var homeOrder by mutableStateOf(prefs.getString("homeOrder","balances,accounts,activity,privacy")?:"balances,accounts,activity,privacy");private set
 var shortcut by mutableStateOf("");private set
 var bankReviewRequest by mutableIntStateOf(0);private set
 fun openBankReviews(){bankReviewRequest++}
 var message by mutableStateOf("");private set
 var labResult by mutableStateOf<ParseResult?>(null);private set
 var labHistory by mutableStateOf<List<ParseResult.Candidate>>(emptyList());private set
 private var labKeys=mutableSetOf<String>()
 private val labIgnoredRules=mutableSetOf<String>()
 private var labSender=""
 private var labBody=""
 var restorePreview by mutableStateOf<Snapshot?>(null);private set
 fun t(ar:String,en:String)=if(arabic)ar else en
 fun amount(m:Money)=if(hidden)"••••••" else {
  val text=if(currencyCode)java.math.BigDecimal.valueOf(m.minor,m.currency.scale).toPlainString()+" "+m.currency.name else m.format()
  if(arabicDigits)text.map{if(it in '0'..'9')('٠'+(it-'0'))else it}.joinToString("") else text
 }
 fun appearance(key:String,value:Boolean){
  when(key){"compact"->compact=value;"arabicDigits"->arabicDigits=value;"accountCards"->accountCards=value;"reduceMotion"->reduceMotion=value;"haptics"->haptics=value;"currencyCode"->currencyCode=value;else->return}
  prefs.edit().putBoolean(key,value).apply()
  if(!locked&&key in setOf("reviewNotices","publicNotices"))BankNotices.review(getApplication(),snapshot.sms.count{it.status=="REVIEW"})
 }
 fun changeFont(value:String){require(value in setOf("sans","serif","cairo","noto"));fontStyle=value;prefs.edit().putString("fontStyle",value).apply()}
 fun moveHomeSection(key:String,delta:Int){val list=homeOrder.split(",").toMutableList();val i=list.indexOf(key);if(i<0||i+delta !in list.indices)return;java.util.Collections.swap(list,i,i+delta);homeOrder=list.joinToString(",");prefs.edit().putString("homeOrder",homeOrder).apply()}
 fun requestShortcut(action:String?){shortcut=when(action){"app.mali.EXPENSE"->"EXPENSE";"app.mali.INCOME"->"INCOME";"app.mali.TRANSFER"->"TRANSFER";"app.mali.REVIEW"->"REVIEW";"app.mali.BUDGET"->"BUDGET";else->""}}
 fun consumeShortcut(){shortcut=""}
 fun toggleHidden(){hidden=!hidden;prefs.edit().putBoolean("hidden",hidden).apply()}
 fun setLanguage(){arabic=!arabic;prefs.edit().putBoolean("arabic",arabic).apply()}
 fun changeTheme(v:String){theme=v;prefs.edit().putString("theme",v).apply()}
 fun changePalette(v:String){palette=v;prefs.edit().putString("palette",v).apply()}
 fun clearMessage(){message=""}
 private fun id()=UUID.randomUUID().toString()
 private fun perform(block:suspend ()->Unit){
  if(busy){message=t("توجد عملية جارية؛ حاول بعد اكتمالها.","Another operation is running; try after it finishes.");return}
  busy=true;message=""
  viewModelScope.launch{
   try{block()}catch(e:CancellationException){throw e}catch(_:Exception){message=t("تعذر إكمال العملية. تحقق من البيانات أو كلمة المرور.","Operation failed. Check input or password.")}
   finally{busy=false;if(lockAfterWork){lockAfterWork=false;lock()}else if(pendingInboxDrain&&!locked){pendingInboxDrain=false;syncSms()}}
  }
 }
 fun unlock(pin:String,confirm:String=""){
  if(busy)return
  if(!configured&&pin!=confirm){message=t("الرمزان غير متطابقين","PINs do not match");return}
  if(vault.waitSeconds()>0){message=t("انتظر قبل المحاولة مجددًا","Wait before retrying");return}
  perform{
   val raw=withContext(Dispatchers.IO){val chars=pin.toCharArray();try{if(vault.configured())vault.unlock(chars)else vault.setup(chars)}finally{chars.fill('\u0000')}}
   openRaw(raw)
  }
 }
 private suspend fun openRaw(raw:ByteArray){
  val opened=withContext(Dispatchers.IO){
   var database:MaliDatabase?=null
   try{
    val d=MaliDatabase.open(getApplication(),raw);database=d
    val r=JournalRepository(d);BankRepository(d).scrubSensitive(BankParser::sensitive);inboxKey=inbox.open(raw);Triple(d,r,r.snapshot())
   }catch(e:Exception){database?.close();throw e}finally{raw.fill(0)}
  }
  db=opened.first;repo=opened.second;snapshot=opened.third;configured=true;locked=lockAfterWork
  if(lockAfterWork)return
  syncInboxConfig();drainInboxInternal()
  withContext(Dispatchers.IO){LedgerExtras(checkNotNull(db)).purgeExpired(System.currentTimeMillis()-trashDays.toLong()*86400000L)};refresh()
 }
 fun unlockBiometric(raw:ByteArray){if(!locked||busy){raw.fill(0);return};perform{openRaw(raw)}}
 fun recover(token:String,pin:String,confirm:String){
  if(!locked||pin!=confirm)return
  perform{
   val raw=withContext(Dispatchers.IO){val chars=pin.toCharArray();try{vault.recover(token,chars)}finally{chars.fill('\u0000')}}
   openRaw(raw)
  }
 }
 fun generateRecovery(pin:String){if(!locked)perform{
  recoveryToken=withContext(Dispatchers.IO){val chars=pin.toCharArray();try{vault.createRecovery(chars)}finally{chars.fill('\u0000')}}
  recoveryReady=true
 }}
 fun dismissRecovery(){recoveryToken=null}
 fun updateBiometricEnabled(enabled:Boolean){biometricEnabled=enabled}
 fun securityMessage(ar:String,en:String){message=t(ar,en)}
 fun setLockDelay(seconds:Int){require(seconds in setOf(0,30,60,300));lockDelaySeconds=seconds;prefs.edit().putInt("lockDelay",seconds).apply()}
 fun setScreenshots(allowed:Boolean){screenshotsAllowed=allowed;prefs.edit().putBoolean("screenshots",allowed).apply()}
 fun updateTrashDays(days:Int){if(!locked)perform{require(days in 1..365);trashDays=days;prefs.edit().putInt("trashDays",days).apply();withContext(Dispatchers.IO){LedgerExtras(checkNotNull(db)).purgeExpired(System.currentTimeMillis()-days.toLong()*86400000L)};refresh()}}
 fun setNotice(key:String,value:Boolean){
  when(key){"smsNotices"->smsNotices=value;"reviewNotices"->reviewNotices=value;"publicNotices"->publicNotices=value;"budgetNotices"->budgetNotices=value;"debtNotices"->debtNotices=value;else->return}
  prefs.edit().putBoolean(key,value).apply()
  if(!locked&&key in setOf("reviewNotices","publicNotices"))BankNotices.review(getApplication(),snapshot.sms.count{it.status=="REVIEW"})
 }
 fun restartFinancialLedger(pin:String){
  if(locked)return
  perform{
   // Require the current PIN, stop capture, and preserve the vault and appearance settings.
   withContext(Dispatchers.IO){
    val chars=pin.toCharArray();val raw=try{vault.unlock(chars)}finally{chars.fill('\u0000')};raw.fill(0)
    inbox.beginReplacement()
   }
   try{
    withContext(Dispatchers.IO){checkNotNull(repo).replace(Snapshot());inbox.rotateGeneration()}
   }catch(e:Exception){syncInboxConfig();throw e}
   importPreview=null;restorePreview=null;restoreSettings=null;importResult="";smsIssue=""
   refresh();syncInboxConfig()
   BankNotices.review(getApplication(),0)
   message=t("بدأت سجلًا ماليًا جديدًا مع بقاء إعدادات الحماية","New financial ledger started; security settings preserved")
  }
 }
 fun eraseVault(pin:String){
  if(locked)return
  perform{
   val ctx=getApplication<Application>()
   withContext(Dispatchers.IO){val chars=pin.toCharArray();val raw=try{vault.unlock(chars)}finally{chars.fill('\u0000')};raw.fill(0);inbox.configure(false,emptySet())}
   locked=true;resetOnlineUpdate();dismissUpdate();snapshot=Snapshot();inboxKey=null;importPreview=null;smsIssue="";importResult="";importProgress=null;restorePreview=null;availableSenders=emptyList();recoveryToken=null
   db?.close();db=null;repo=null
   withContext(Dispatchers.IO){
    BackupReminder.schedule(ctx,0);vault.destroy();BiometricVault(ctx).disable()
    check(ctx.deleteDatabase("mali.db")||!ctx.getDatabasePath("mali.db").exists())
    inbox.wipe()
    java.security.KeyStore.getInstance("AndroidKeyStore").apply{load(null);deleteEntry("mali-sms-allow-bank-inbox-v1")}
    prefs.edit().clear().commit()
   }
   BankNotices.review(ctx,0)
   configured=false;biometricEnabled=false;recoveryReady=false;smsEnabled=false;hidden=true;lockDelaySeconds=0;screenshotsAllowed=false;smsNotices=false;reviewNotices=true;publicNotices=false;budgetNotices=false;debtNotices=false;backupReminderDays=0;arabic=true;theme="system";palette="emerald";compact=false;arabicDigits=false;accountCards=true;reduceMotion=false;haptics=false;fontStyle="sans";onboardingDone=false;currencyCode=false;homeOrder="balances,accounts,activity,privacy";shortcut="";retentionDays=90;trashDays=30;restoreSettings=null;labHistory=emptyList();labResult=null;labKeys.clear();labIgnoredRules.clear();labSender="";labBody=""
  }
 }

 fun lock(){
  if(busy){stopImport.set(true);locked=true;lockAfterWork=true;return}
  locked=true;resetOnlineUpdate();dismissUpdate();recoveryToken=null;snapshot=Snapshot();labHistory=emptyList();labResult=null;labKeys.clear();labIgnoredRules.clear();labBody="";labSender="";restorePreview=null;restoreSettings=null;message=""
  inboxKey=null;availableSenders=emptyList();importPreview=null;smsIssue="";importResult="";importProgress=null;db?.close();db=null;repo=null;configured=vault.configured()
 }
 private suspend fun refresh(){
  val previousReviewCount=snapshot.sms.count{it.status=="REVIEW"}
  snapshot=withContext(Dispatchers.IO){checkNotNull(repo).snapshot()}
  val nextReviewCount=snapshot.sms.count{it.status=="REVIEW"}
  if(nextReviewCount!=previousReviewCount)BankNotices.review(getApplication(),nextReviewCount)
  val today=LocalDate.now()
  if(budgetNotices&&snapshot.budgets.any{b->runCatching{val st=Planning.budget(snapshot,b,today);java.math.BigInteger.valueOf(st.spent).multiply(java.math.BigInteger.valueOf(100))>=java.math.BigInteger.valueOf(st.limit).multiply(java.math.BigInteger.valueOf(st.warning.toLong()))}.getOrDefault(false)}){
   if(prefs.getString("lastBudgetNotice","")!=today.toString()){BankNotices.budget(getApplication());prefs.edit().putString("lastBudgetNotice",today.toString()).apply()}
  }
  if(debtNotices&&snapshot.plans.any{it.kind=="DEBT"&&LocalDate.parse(it.due)<=today&&Planning.remaining(snapshot,it)>0}){
   if(prefs.getString("lastDebtNotice","")!=today.toString()){BankNotices.debt(getApplication());prefs.edit().putString("lastDebtNotice",today.toString()).apply()}
  }
 }
 private suspend fun syncInboxConfig()=withContext(Dispatchers.IO){
  val senders=snapshot.senders.filter{it.enabled}
  val apps=senders.filter{it.channel=="NOTIFICATION"&&it.packageName!=null&&it.signerSha256!=null}.groupBy{checkNotNull(it.packageName)}
   .mapNotNull{(pkg,links)->val signer=links.map{it.signerSha256}.distinct().singleOrNull()?:return@mapNotNull null;pkg to NotificationApproval(signer,links.minOf{it.approvedAt})}.toMap()
  inbox.configure(smsEnabled,senders.filter{it.channel=="SMS"}.map{BankParser.sender(it.address)}.toSet(),apps)
 }
 fun approveNotificationSource(pkg:String,accountId:String,suffix:String){
  if(locked)return
  perform{
   val signer=withContext(Dispatchers.IO){BankNotificationSources.signer(getApplication(),pkg)}?:error("App identity unavailable")
   require(pkg!=getApplication<Application>().packageName&&snapshot.accounts.any{it.id==accountId}&&(suffix.isBlank()||suffix.matches(Regex("[0-9]{4}"))))
   val address=BankNotificationSources.address(pkg)
   val source=BankSender(BankParser.eventId(address,0,accountId+":"+suffix),address,accountId,suffix.ifBlank{null},true,"NOTIFICATION",pkg,signer,System.currentTimeMillis())
   withContext(Dispatchers.IO){BankRepository(checkNotNull(db)).sender(source)}
   refresh();syncInboxConfig()
  }
 }
 fun updateSmsEnabled(enabled:Boolean){
  if(locked)return
  perform{smsEnabled=enabled;prefs.edit().putBoolean("smsEnabled",enabled).apply();syncInboxConfig();if(enabled)drainInboxInternal()}
 }
 fun loadSenders(){if(!locked)perform{smsWork{availableSenders=withContext(Dispatchers.IO){SmsImport.senders(getApplication())};if(availableSenders.isEmpty())smsIssue=t("لم يرجع النظام أسماء مرسلين. يمكنك إدخال الاسم يدويًا.","Android returned no senders. Enter the sender manually.")}}}
 fun saveSender(address:String,accountId:String?,suffix:String,auto:Boolean,editingId:String?=null,onSaved:()->Unit={}){
  if(locked)return
  perform{
   val normalized=BankParser.sender(address);require(normalized.length in 1..90&&(suffix.isBlank()||suffix.matches(Regex("[0-9]{4}"))))
   val mappingId=editingId?:BankParser.eventId(normalized,0,(accountId.orEmpty()+":"+suffix))
   withContext(Dispatchers.IO){
    val bank=BankRepository(checkNotNull(db))
    bank.sender(BankSender(mappingId,address.trim(),accountId,suffix.ifBlank{null},auto))
    val engine=BankEngine(checkNotNull(repo),bank)
    snapshot.sms.filter{it.status=="REVIEW"&&it.reason=="account"&&it.channel=="SMS"&&it.sender==normalized}.sortedBy{it.received}.forEach{engine.retryMapped(it)}
   }
   refresh();syncInboxConfig();onSaved()
  }
 }
 fun bindExceptionGroup(eventIds:Set<String>,accountId:String,onSaved:()->Unit={}){
  if(locked||busy||eventIds.isEmpty())return
  perform{
   val group=snapshot.sms.filter{it.id in eventIds&&it.status=="REVIEW"&&it.reason=="account"}
   require(group.size==eventIds.size)
   val first=group.first()
   val parsed=first.body?.let{BankParsing.parse(first.sender,it)} as? BankResult.Candidate?:error("Missing transaction")
   val account=snapshot.accounts.single{it.id==accountId&&it.currency==parsed.amount.currency.name}
   require(group.all{e->e.sender==first.sender&&e.channel==first.channel&&(e.body?.let{BankParsing.parse(e.sender,it)} as? BankResult.Candidate)?.let{it.amount.currency==parsed.amount.currency&&it.suffix==parsed.suffix}==true})
   val source=snapshot.senders.first{it.enabled&&it.channel==first.channel&&BankParser.sender(it.address)==first.sender}
   val existing=snapshot.senders.filter{it.enabled&&it.channel==first.channel&&BankParser.sender(it.address)==first.sender&&it.suffix==parsed.suffix&&snapshot.accounts.any{a->a.id==it.accountId&&a.currency==account.currency}}
   require(existing.isEmpty()||existing.all{it.accountId==account.id}){"A different account is already linked"}
   val link=source.copy(id=existing.singleOrNull()?.id?:BankParser.eventId(source.address,0,account.id+":"+parsed.suffix.orEmpty()),accountId=account.id,suffix=parsed.suffix,auto=true)
   val done=withContext(Dispatchers.IO){
    val bank=BankRepository(checkNotNull(db));bank.sender(link)
    val engine=BankEngine(checkNotNull(repo),bank)
    group.sortedBy{it.received}.count{engine.retryMapped(it)}
   }
   refresh();syncInboxConfig();message=t("سُجلت "+done+" من "+group.size+" حركة؛ بقيت الحالات غير المحسومة.","Posted "+done+" of "+group.size+"; ambiguous cases remain.");onSaved()
  }
 }
 fun createBankAccount(e:BankEvent,name:String,type:String){
  if(locked)return
  perform{
   val parsed=e.body?.let{BankParsing.parse(e.sender,it)} as? BankResult.Candidate?:error("Missing amount")
   val a=Account(id(),name.trim(),parsed.amount.currency.name,type)
   val suffix=parsed.suffix
   val sender=snapshot.senders.firstOrNull{BankParser.sender(it.address)==e.sender}?.address?:e.sender
   val normalized=BankParser.sender(sender)
   val mapping=if(e.channel=="NOTIFICATION"){
    val source=snapshot.senders.first{it.channel=="NOTIFICATION"&&BankParser.sender(it.address)==e.sender}
    source.copy(id=BankParser.eventId(source.address,0,a.id+":"+suffix.orEmpty()),accountId=a.id,suffix=suffix)
   }else BankSender(BankParser.eventId(normalized,0,a.id+":"+suffix.orEmpty()),sender,a.id,suffix,true)
   withContext(Dispatchers.IO){
    val bank=BankRepository(checkNotNull(db));bank.createMappedAccount(a,mapping)
    val engine=BankEngine(checkNotNull(repo),bank)
    snapshot.sms.filter{it.status=="REVIEW"&&it.reason=="account"&&it.sender==e.sender&&it.channel==e.channel}.sortedBy{it.received}.forEach{engine.retryMapped(it)}
   }
   refresh();syncInboxConfig()
  }
 }
 fun confirmBankPair(pair:BankPair,learn:Boolean,debitMode:FeeMode?=null,creditMode:FeeMode?=null,onSaved:()->Unit={}){if(!locked)perform{
  val ok=withContext(Dispatchers.IO){BankEngine(checkNotNull(repo),BankRepository(checkNotNull(db))).confirmPair(pair,learn,debitMode,creditMode)}
  refresh();message=if(ok)t("تم تسجيل التحويل الداخلي مرة واحدة","Internal transfer recorded once")else t("التحويل يحتاج مراجعة إضافية","Transfer needs further review");if(ok)onSaved()
 }}
 fun confirmExternalTransfer(e:BankEvent,account:Account,category:String,opening:Boolean,feeMode:FeeMode?=null,onSaved:()->Unit={}){if(!locked)perform{
  val p=e.body?.let{BankParsing.parse(e.sender,it)} as? BankResult.Candidate?:error("Missing transfer")
  require(p.transfer&&!p.refund)
  val posted=withContext(Dispatchers.IO){BankEngine(checkNotNull(repo),BankRepository(checkNotNull(db))).confirm(e,account,p.amount,p.income,p.merchant.ifBlank{t("تحويل خارجي","External transfer")},category,false,opening,true,feeMode=feeMode)}
  refresh();message=if(posted)t("تم تسجيل التحويل الخارجي","External transfer recorded")else t("تكرار أو تعارض — لم تسجل حركة","Duplicate or conflict — not posted");if(posted)onSaved()
 }}
 fun confirmBankRefund(e:BankEvent,original:Entry,onSaved:()->Unit={}){if(!locked)perform{
  val parsed=e.body?.let{BankParsing.parse(e.sender,it)} as? BankResult.Candidate?:error("Missing refund")
  val ok=withContext(Dispatchers.IO){BankEngine(checkNotNull(repo),BankRepository(checkNotNull(db))).confirmRefund(e,original,parsed.amount)}
  refresh();message=if(ok)t("تم ربط الاسترداد بالمصروف","Refund linked to original expense")else t("الاسترداد يحتاج مراجعة","Refund needs review");if(ok)onSaved()
 }}
 fun removeSender(s:BankSender){if(!locked)perform{withContext(Dispatchers.IO){BankRepository(checkNotNull(db)).removeSender(s.id)};refresh();syncInboxConfig()}}
 fun previewImport(date:String,endDate:String){
  if(locked)return
  if(!SmsImport.canRead(getApplication())){smsIssue=t("فعّل قراءة الرسائل أولًا من الصلاحيات.","Enable SMS reading first.");return}
  if(snapshot.senders.none{it.enabled&&it.channel=="SMS"}){smsIssue=t("أضف مرسلًا بنكيًا أولًا.","Add an approved sender first.");return}
  perform{smsWork{
   importResult="";importPreview=null
   val start=SmsImport.parseDate(date);val end=SmsImport.parseDate(endDate)
   if(start>end||end>LocalDate.now()){smsIssue=t("تحقق من ترتيب التاريخين وألا تكون النهاية في المستقبل.","Check date order; end cannot be in the future.");return@smsWork}
   val zone=ZoneId.systemDefault()
   val from=start.atStartOfDay(zone).toInstant().toEpochMilli();val until=end.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
   val approved=snapshot.senders.filter{it.enabled&&it.channel=="SMS"}.map{it.address}.toSet()
   val existing=snapshot.sms.map{it.id}.toHashSet()
   stopImport.set(false);importScanning=true
   try{
    importPreview=withContext(Dispatchers.IO){
     val batch=SmsImport.messages(getApplication(),approved,from,until){if(stopImport.get())throw java.util.concurrent.CancellationException("Import stopped")}
     val fresh=batch.messages.filterNot{BankParser.eventId(it.sender,it.date,it.body) in existing}
     batch.copy(messages=fresh,duplicates=batch.messages.size-fresh.size)
    }
   }catch(e:CancellationException){if(!stopImport.get())throw e;importResult=t("أُلغي البحث؛ لم تسجل حركات.","Scan cancelled; nothing posted.")}
   finally{importScanning=false}
  }}
 }
 fun previewPastedSms(sender:String,body:String,date:String){
  if(locked||busy)return
  if(snapshot.senders.none{it.enabled&&it.channel=="SMS"&&BankParser.sender(it.address)==BankParser.sender(sender)}){smsIssue=t("اختر مرسلًا معتمدًا.","Choose an approved sender.");return}
  if(!BankParser.eligible(body)){smsIssue=t("النص ليس عملية مالية مؤهلة أو يحتوي على معلومات حساسة. لم يُحفظ.","Not an eligible financial SMS or contains sensitive information. Nothing saved.");return}
  perform{smsWork{
   val day=SmsImport.parseDate(date)
   require(day<=LocalDate.now())
   val timestamp=day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
   importResult=""
   val key=BankParser.eventId(sender,timestamp,body.trim())
   if(snapshot.sms.any{it.id==key}){smsIssue=t("هذه الرسالة اليدوية موجودة مسبقًا.","This manual message is already present.");return@smsWork}
   importPreview=SmsImport.Batch(listOf(IncomingSms(sender,timestamp,body.trim())),false,1,0,true)
  }}
 }
 fun cancelImport(){if(!busy)importPreview=null else stopImportWork()}
 fun applyImport(reviewOnly:Boolean=false){val batch=importPreview?:return;if(!locked&&!batch.truncated)perform{smsWork{
  stopImport.set(false)
  var failures=batch.failed;var processed=0;var duplicates=batch.duplicates;var ignored=batch.skipped
  val previous=snapshot.sms.map{it.id}.toSet()
  importProgress=0 to batch.messages.size
  try{
   val bank=BankRepository(checkNotNull(db));val engine=BankEngine(checkNotNull(repo),bank)
   withContext(Dispatchers.IO){
    var reviewCount=bank.unresolvedCount()
    for((i,sms) in batch.messages.withIndex()){
     if(stopImport.get())break
     try{when(engine.accept(sms,allowAuto=!batch.manual&&!reviewOnly)){
      BankEngine.AcceptOutcome.DUPLICATE->duplicates++
      BankEngine.AcceptOutcome.IGNORED->ignored++
      BankEngine.AcceptOutcome.UNAPPROVED->failures++
      BankEngine.AcceptOutcome.CAPTURED->Unit
     }}catch(e:CancellationException){throw e}catch(_:Exception){failures++}
     val nextReviewCount=bank.unresolvedCount();if(nextReviewCount!=reviewCount){reviewCount=nextReviewCount;BankNotices.review(getApplication(),reviewCount)}
     processed=i+1
     if(i%10==0||i==batch.messages.lastIndex)withContext(Dispatchers.Main){importProgress=processed to batch.messages.size}
    }
   }
   refresh()
   val added=snapshot.sms.filter{it.id !in previous}
   val posted=added.count{it.status=="POSTED"};val pending=added.count{it.status=="REVIEW"}
   duplicates+=added.count{it.status=="DUPLICATE"}
   val remaining=batch.messages.size-processed
   importResult=t("مسجلة: $posted • استثناءات: $pending • مكررة: $duplicates • مستبعدة: $ignored • فشل: $failures • متبقية: $remaining","Posted: $posted • Exceptions: $pending • Duplicates: $duplicates • Excluded: $ignored • Failed: $failures • Remaining: $remaining")
   if(remaining>0)importResult+=" • "+t("أعد استيراد الفترة لاستكمالها","Reimport the same range to resume")
   importPreview=null
   if(failures>0)smsIssue=t("بعض الرسائل لم تُعالج. أعد استيراد الفترة نفسها؛ الحركات الموجودة لن تتكرر.","Some messages failed. Retry the same period; existing records are deduplicated.")
  }finally{importProgress=null}
 }}}
 private suspend fun drainInboxInternal(force:Boolean=false){
  if(!smsEnabled&&!force&&snapshot.senders.none{it.enabled&&it.channel=="NOTIFICATION"})return
  val key=inboxKey?:return
  var failures=0
  withContext(Dispatchers.IO){
   val bank=BankRepository(checkNotNull(db));val engine=BankEngine(checkNotNull(repo),bank)
   var reviewCount=bank.unresolvedCount()
   for(file in inbox.pending()){
    try{val item=inbox.read(file,key);if(item.channel=="SMS"&&!smsEnabled&&!force)continue
     if(engine.accept(item)==BankEngine.AcceptOutcome.UNAPPROVED){failures++;continue};inbox.acknowledge(file)}catch(e:CancellationException){throw e}catch(_:StaleBankEnvelope){inbox.acknowledge(file);failures++}catch(_:Exception){failures++}
    val nextReviewCount=bank.unresolvedCount();if(nextReviewCount!=reviewCount){reviewCount=nextReviewCount;BankNotices.review(getApplication(),reviewCount)}
   }
   bank.expire(System.currentTimeMillis()-retentionDays.toLong()*86400000L)
  }
  refresh();if(failures>0)message=t("بعض الرسائل ما زالت محفوظة لإعادة المحاولة","Some encrypted messages remain for retry")
 }
 fun syncSms(){if(locked||!smsEnabled&&snapshot.senders.none{it.enabled&&it.channel=="NOTIFICATION"})return;if(busy){pendingInboxDrain=true;return};perform{drainInboxInternal()}}
 fun processCapturedSms(){if(!locked&&!busy)perform{drainInboxInternal(true)}}
 fun confirmBank(e:BankEvent,account:Account,amount:String,income:Boolean,title:String,category:String,learn:Boolean,opening:Boolean=false,feeMode:FeeMode?=null,rememberFee:Boolean=false,onSaved:()->Unit={}){
  if(locked)return
  perform{
   val value=Money.parse(amount,Currency.valueOf(account.currency))
   val posted=withContext(Dispatchers.IO){
    val repository=checkNotNull(repo);val engine=BankEngine(repository,BankRepository(checkNotNull(db)))
    val saved=engine.confirm(e,account,value,income,title,category,learn,opening,feeMode=feeMode,rememberFee=rememberFee)
    if(saved&&e.reason=="direction"){
     val after=repository.bankSnapshot()
     val zone=ZoneId.systemDefault();val month=Instant.ofEpochMilli(e.received).atZone(zone).toLocalDate().withDayOfMonth(1)
     after.sms.filter{it.status=="REVIEW"&&it.reason=="direction"&&it.sender==e.sender&&it.channel==e.channel&&it.received>=account.startAt&&Instant.ofEpochMilli(it.received).atZone(zone).toLocalDate()>=month}.sortedBy{it.received}.take(200).forEach{engine.retryMapped(it,true)}
    }
    saved
   }
   refresh();message=if(posted)t("تم تسجيل الحركة","Transaction posted")else t("مرجع مكرر أو متعارض — لم تسجل حركة","Duplicate or conflicting reference — no transaction posted")
   if(posted||snapshot.sms.none{it.id==e.id&&it.status=="REVIEW"})onSaved()
  }
 }
 fun ignoreBank(e:BankEvent,learn:Boolean){if(!locked)perform{
  withContext(Dispatchers.IO){BankRepository(checkNotNull(db)).ignore(e.id,if(learn&&e.body!=null)IgnoreRule(BankParser.template(e.sender,checkNotNull(e.body)),t("نمط بنكي","Bank pattern"))else null)}
  refresh()
 }}
 fun redactBank(e:BankEvent){if(!locked)perform{withContext(Dispatchers.IO){BankRepository(checkNotNull(db)).redact(e.id)};refresh()}}
 fun updateTemplatePack(from:String,to:String){if(!locked)perform{
  val start=SmsImport.parseDate(from);val end=SmsImport.parseDate(to)
  require(start<=end&&end<=LocalDate.now()&&start.plusYears(2)>=end)
  val p=withContext(Dispatchers.IO){TemplatePacks.install(getApplication(),OnlineUpdate.templatePack())}
  BankParsing.activate(p);templatePackVersion=p.version
  val zone=ZoneId.systemDefault()
  val count=withContext(Dispatchers.IO){
   val bank=BankRepository(checkNotNull(db));val engine=BankEngine(checkNotNull(repo),bank)
   snapshot.sms.filter{it.status=="REVIEW"&&it.reason=="direction"&&Instant.ofEpochMilli(it.received).atZone(zone).toLocalDate() in start..end}.sortedBy{it.received}.count{engine.retryMapped(it,true)}
  }
  refresh();message=t("تم تثبيت الحزمة وتسجيل $count حركة موثقة","Signed pack installed; posted $count verified movements")
 }}
 fun disableTemplatePack(){if(!locked)perform{
  withContext(Dispatchers.IO){TemplatePacks.builtInsOnly(getApplication())}
  BankParsing.activate(TemplatePack(0,emptyList()));templatePackVersion=0;refresh()
 }}
 fun reprocessAccount(accountId:String){if(!locked)perform{
  val count=withContext(Dispatchers.IO){
   val bank=BankRepository(checkNotNull(db));val engine=BankEngine(checkNotNull(repo),bank)
   snapshot.sms.filter{it.status=="REVIEW"&&it.reason in setOf("account","direction","ready")&&BankEngine.mapped(snapshot,it)?.account?.id==accountId}.sortedBy{it.received}.count{engine.retryMapped(it,true)}
  }
  refresh();message=t("تم تحليل الحركات؛ سُجلت $count حركة موثقة","Reprocessed evidence; posted $count verified movements")
 }}
 fun reprocessBank(from:String,to:String){if(!locked)perform{
  val start=SmsImport.parseDate(from);val end=SmsImport.parseDate(to)
  require(start<=end&&end<=LocalDate.now()&&start.plusYears(2)>=end)
  val zone=ZoneId.systemDefault()
  val count=withContext(Dispatchers.IO){
   val bank=BankRepository(checkNotNull(db));val engine=BankEngine(checkNotNull(repo),bank)
   val eligible=snapshot.sms.filter{e->e.status=="REVIEW"&&e.reason in setOf("account","direction")&&Instant.ofEpochMilli(e.received).atZone(zone).toLocalDate() in start..end}.sortedBy{it.received}
   eligible.count{engine.retryMapped(it,true)}
  }
  refresh();message=t("تم تسجيل $count حركة موثقة؛ بقيت الحالات الملتبسة للمراجعة","Posted $count verified movements; ambiguous cases remain")
 }}
 fun removeTemplate(r:BankTemplate){if(!locked)perform{withContext(Dispatchers.IO){BankRepository(checkNotNull(db)).removeTemplate(r.id)};refresh()}}
 fun setRetention(days:Int){if(!locked)perform{require(days in 1..3650);retentionDays=days;prefs.edit().putInt("retentionDays",days).apply();withContext(Dispatchers.IO){BankRepository(checkNotNull(db)).expire(System.currentTimeMillis()-days.toLong()*86400000L)};refresh()}}
 fun addAccount(name:String,currency:Currency,type:String,opening:String,startDay:LocalDate=LocalDate.now()){
  if(locked)return
  perform{
   require(startDay<=LocalDate.now())
   val start=startDay.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
   val a=Account(id(),name.trim(),currency.name,type,start)
   val value=Money.parse(opening.ifBlank{"0"},currency)
   val e=if(value.minor==0L)null else Entry(id(),a.id,null,Kind.OPENING.name,currency.name,value.minor,t("رصيد افتتاحي","Opening balance"),"",start)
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
 fun monthEntries()=snapshot.activeEntries.filter{Instant.ofEpochMilli(it.date).atZone(ZoneId.systemDefault()).toLocalDate().let{YearMonth.from(it)==YearMonth.now()}}
 fun monthlyTotal(kind:Kind,c:Currency)=app.mali.ledger.Ledger.total(kind,c,monthEntries().map{it.journal()})
 fun budgetSpent(b:Budget):Money{
  val c=Currency.valueOf(b.currency)
  if(b.category=="*")return app.mali.ledger.Ledger.total(Kind.EXPENSE,c,monthEntries().map{it.journal()})
  return monthEntries().filter{it.currency==b.currency&&it.kind in listOf("EXPENSE","REFUND")}.fold(Money(c,0)){sum,e->
   val parts=snapshot.splits.filter{it.entryId==e.id}
   val minor=if(parts.isNotEmpty())parts.filter{it.category==b.category}.fold(0L){a,p->Math.addExact(a,p.minor)}else if(e.category==b.category)e.minor else 0L
   sum+Money(c,if(e.kind=="REFUND")-minor else minor)
  }
 }
 var verifiedUpdate by mutableStateOf<java.io.File?>(null);private set
 fun addReceipt(entryId:String,uri:Uri){if(!locked&&!hidden)perform{
  withContext(Dispatchers.IO){val raw=ReceiptImages.read(getApplication(),uri);try{ReceiptRepository(checkNotNull(db)).add(entryId,raw)}finally{raw.fill(0)}};refresh()
 }}
 fun removeReceipt(id:String){if(!locked)perform{withContext(Dispatchers.IO){ReceiptRepository(checkNotNull(db)).remove(id)};refresh()}}
 var onlineRelease by mutableStateOf<UpdatePolicy.Release?>(null);private set
 var updateState by mutableStateOf("IDLE");private set
 var updateBytes by mutableLongStateOf(0);private set
 private var updateJob:Job?=null
 fun checkOnlineUpdate(){
  if(locked||busy||updateJob?.isActive==true)return
  dismissUpdate();onlineRelease=null;updateBytes=0;updateState="CHECKING"
  updateJob=viewModelScope.launch{
   try{
    val release=OnlineUpdate.check()
    if(!locked){onlineRelease=release.takeIf{it.isNewer(BuildConfig.VERSION_CODE.toLong())};updateState=if(onlineRelease!=null)"AVAILABLE" else "CURRENT"}
   }catch(e:CancellationException){throw e}catch(_:Exception){if(!locked)updateState="CHECK_FAILED"}
  }
 }
 fun downloadOnlineUpdate(){
  val release=onlineRelease?:return
  if(locked||busy||updateJob?.isActive==true||!release.isNewer(BuildConfig.VERSION_CODE.toLong()))return
  dismissUpdate();updateBytes=0;updateState="DOWNLOADING"
  updateJob=viewModelScope.launch{
   val directory=java.io.File(getApplication<Application>().cacheDir,"local-update")
   val file=java.io.File(directory,"Mali-online-"+UUID.randomUUID()+".apk")
   var handedOff=false
   try{
    withContext(Dispatchers.IO){check(directory.isDirectory||directory.mkdirs())}
    OnlineUpdate.download(release,file){bytes->withContext(Dispatchers.Main){updateBytes=bytes}}
    updateState="VERIFYING"
    withContext(Dispatchers.IO){LocalUpdate.verifyFile(getApplication(),file,release.code)}
    if(!locked){verifiedUpdate=file;handedOff=true;updateState="READY"}
   }catch(e:CancellationException){throw e}catch(_:Exception){if(!locked)updateState="DOWNLOAD_FAILED"}
   finally{if(!handedOff)withContext(NonCancellable+Dispatchers.IO){file.delete()}}
  }
 }
 fun cancelOnlineUpdate(){updateJob?.cancel();updateState=if(onlineRelease!=null)"AVAILABLE" else "IDLE";updateBytes=0}
 fun resetOnlineUpdate(){cancelOnlineUpdate();onlineRelease=null;updateState="IDLE"}
 fun verifyUpdate(uri:Uri){if(!locked&&updateJob?.isActive!=true)perform{dismissUpdate();verifiedUpdate=withContext(Dispatchers.IO){LocalUpdate.prepare(getApplication(),uri)};updateState="READY";message=t("تمت مطابقة التوقيع والهوية والإصدار","Signer, package and version match")}}
 fun dismissUpdate(){verifiedUpdate?.delete();verifiedUpdate=null;if(updateState=="READY")updateState=if(onlineRelease!=null)"AVAILABLE" else "IDLE"}
 fun installUpdate(){val file=verifiedUpdate?:return;if(!locked){try{LocalUpdate.install(getApplication(),file);verifiedUpdate=null;updateState="IDLE"}catch(_:Exception){message=t("تعذر فتح مثبت النظام. تحقق من السماح بتثبيت التطبيقات من مالي.","Could not open installer. Check permission to install from Mali.")}}}
 fun exportReport(uri:android.net.Uri,report:FinancialReport,format:String,redacted:Boolean){if(!locked&&!hidden)perform{
  withContext(Dispatchers.IO){checkNotNull(getApplication<Application>().contentResolver.openOutputStream(uri,"wt")).use{out->when(format){"CSV"->Reports.csv(report,redacted,out);"PDF"->Reports.pdf(report,redacted,out);"XLSX"->Reports.xlsx(report,redacted,out);else->error("format")}}}
  message=t("تم تصدير التقرير","Report exported")
 }}
 fun plan(action:suspend (PlanningRepository)->Unit){if(!locked)perform{withContext(Dispatchers.IO){action(PlanningRepository(checkNotNull(db)))};refresh()}}
 fun advanced(action:suspend (LedgerExtras)->Unit){if(!locked)perform{withContext(Dispatchers.IO){action(LedgerExtras(checkNotNull(db)))};refresh()}}
 fun parseDemo(sender:String,allowed:String,body:String){
  if(locked)return
  labSender=sender;labBody=body
  labResult=if(BankParser.sender(sender) !in allowed.split(",").map(BankParser::sender)||BankParser.template(sender,body) in labIgnoredRules)ParseResult.Ignored else when(val p=BankParser.parse(body)){
   BankResult.Ignored->ParseResult.Ignored
   is BankResult.Review->ParseResult.Review(p.reason)
   is BankResult.Candidate->ParseResult.Candidate(p.amount,p.income,p.merchant)
  }
 }
 fun confirmDemo(){
  val c=labResult as? ParseResult.Candidate?:return
  val k=SmsParser.eventKey(labSender,labBody)
  if(labKeys.add(k)){labHistory=listOf(c)+labHistory;message=t("سُجلت حركة تجريبية فقط","Demo transaction recorded only")}else message=t("هذه الرسالة التجريبية سُجلت بالفعل","This demo message was already recorded")
  labResult=null;labBody="";labSender=""
 }
 fun ignoreDemo(){
  if(locked||labBody.isBlank()||labResult is ParseResult.Ignored)return
  labIgnoredRules.add(BankParser.template(labSender,labBody))
  labResult=ParseResult.Ignored;labBody="";labSender=""
 }
 fun removeRule(r:IgnoreRule){perform{withContext(Dispatchers.IO){checkNotNull(repo).removeRule(r.id)};refresh()}}
 fun updateBackupReminder(days:Int){require(days in setOf(0,7,14,30));backupReminderDays=days;prefs.edit().putInt("backupReminderDays",days).apply();BackupReminder.schedule(getApplication(),days)}
 private fun portableSettings()=org.json.JSONObject().put("arabic",arabic).put("theme",theme).put("palette",palette).put("hidden",hidden).put("lockDelay",lockDelaySeconds).put("screenshots",screenshotsAllowed).put("trashDays",trashDays).put("retentionDays",retentionDays).put("smsNotices",smsNotices).put("reviewNotices",reviewNotices).put("publicNotices",publicNotices).put("budgetNotices",budgetNotices).put("debtNotices",debtNotices).put("backupReminderDays",backupReminderDays).put("compact",compact).put("arabicDigits",arabicDigits).put("accountCards",accountCards).put("reduceMotion",reduceMotion).put("haptics",haptics).put("fontStyle",fontStyle).put("currencyCode",currencyCode).put("homeOrder",homeOrder).put("onboardingDone",onboardingDone)
 private fun restorePortableSettings(j:org.json.JSONObject){
  if(j.optBoolean("onboardingDone",onboardingDone))finishOnboarding()
  listOf("compact" to compact,"arabicDigits" to arabicDigits,"accountCards" to accountCards,"reduceMotion" to reduceMotion,"haptics" to haptics,"currencyCode" to currencyCode).forEach{(k,v)->appearance(k,j.optBoolean(k,v))}
  changeFont(j.optString("fontStyle",fontStyle).takeIf{it in setOf("sans","serif","cairo","noto")}?:fontStyle)
  val order=j.optString("homeOrder",homeOrder);if(order.split(",").let{it.size==4&&it.toSet()==setOf("balances","accounts","activity","privacy")}){homeOrder=order;prefs.edit().putString("homeOrder",order).apply()}
  arabic=j.optBoolean("arabic",arabic);theme=j.optString("theme",theme).takeIf{it in setOf("system","light","dark")}?:theme;palette=j.optString("palette",palette).takeIf{it in setOf("emerald","navy","plum","gold","ocean","charcoal")}?:palette;hidden=j.optBoolean("hidden",hidden)
  lockDelaySeconds=j.optInt("lockDelay",lockDelaySeconds).takeIf{it in setOf(0,30,60,300)}?:lockDelaySeconds;screenshotsAllowed=j.optBoolean("screenshots",screenshotsAllowed);trashDays=j.optInt("trashDays",trashDays).coerceIn(1,365);retentionDays=j.optInt("retentionDays",retentionDays).coerceIn(1,3650)
  smsNotices=j.optBoolean("smsNotices",smsNotices);reviewNotices=j.optBoolean("reviewNotices",reviewNotices);publicNotices=j.optBoolean("publicNotices",publicNotices);budgetNotices=j.optBoolean("budgetNotices",budgetNotices);debtNotices=j.optBoolean("debtNotices",debtNotices)
  prefs.edit().putBoolean("arabic",arabic).putString("theme",theme).putString("palette",palette).putBoolean("hidden",hidden).putInt("lockDelay",lockDelaySeconds).putBoolean("screenshots",screenshotsAllowed).putInt("trashDays",trashDays).putInt("retentionDays",retentionDays).putBoolean("smsNotices",smsNotices).putBoolean("reviewNotices",reviewNotices).putBoolean("publicNotices",publicNotices).putBoolean("budgetNotices",budgetNotices).putBoolean("debtNotices",debtNotices).apply()
  updateBackupReminder(j.optInt("backupReminderDays",backupReminderDays).takeIf{it in setOf(0,7,14,30)}?:backupReminderDays)
 }
 fun export(uri:Uri,password:String){
  if(locked)return
  perform{
   if(withContext(Dispatchers.IO){inbox.pending().isNotEmpty()}){message=t("عالج صندوق الوارد المشفر قبل النسخ الاحتياطي","Process the encrypted inbox before backing up");return@perform}
   val settings=portableSettings()
   withContext(Dispatchers.IO){
    val chars=password.toCharArray();val raw=BackupCodec.encode(checkNotNull(repo).snapshot(),settings)
    val encrypted=try{SealedFile.encrypt(raw,chars)}finally{chars.fill('\u0000');raw.fill(0)}
    val resolver=getApplication<Application>().contentResolver
    checkNotNull(resolver.openOutputStream(uri,"wt")).use{it.write(encrypted)}
   };BackupReminder.schedule(getApplication(),backupReminderDays);message=t("تم تصدير النسخة المشفرة","Encrypted backup exported")
  }
 }
 fun import(uri:Uri,password:String){
  if(locked)return
  perform{
   val bundle=withContext(Dispatchers.IO){
    val resolver=getApplication<Application>().contentResolver
    val bytes=checkNotNull(resolver.openInputStream(uri)).use{stream->
     val output=java.io.ByteArrayOutputStream();val buffer=ByteArray(8192);var total=0
     while(true){val n=stream.read(buffer);if(n<0)break;total+=n;require(total<=SealedFile.maxPlain+49);output.write(buffer,0,n)};output.toByteArray()
    }
    val chars=password.toCharArray();val raw=try{SealedFile.decrypt(bytes,chars)}finally{chars.fill('\u0000')}
    try{BackupCodec.decode(raw) to BackupCodec.settings(raw)}finally{raw.fill(0)}
   }
   restorePreview=bundle.first;restoreSettings=bundle.second
  }
 }
 fun dismissRestore(){restorePreview=null;restoreSettings=null}
 fun restore(merge:Boolean=false){
  val preview=restorePreview?:return
  perform{
   if(!merge)withContext(Dispatchers.IO){inbox.beginReplacement()}
   val safe=preview.copy(senders=preview.senders.map{source->if(source.channel=="NOTIFICATION"&&(!merge||snapshot.senders.none{it.id==source.id}))source.copy(enabled=false)else source})
   try{
    withContext(Dispatchers.IO){if(merge)checkNotNull(repo).merge(safe)else{checkNotNull(repo).replace(safe);inbox.rotateGeneration()}}
   }catch(e:Exception){syncInboxConfig();throw e}
   restorePreview=null;if(!merge)restoreSettings?.let(::restorePortableSettings);restoreSettings=null;refresh();syncInboxConfig();message=t("تمت الاستعادة","Backup restored")}
 }
 override fun onCleared(){db?.close();super.onCleared()}
}
