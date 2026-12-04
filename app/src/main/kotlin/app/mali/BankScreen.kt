package app.mali
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.mali.data.*
import app.mali.money.*
import app.mali.sms.*
import java.time.*
import java.math.BigDecimal
@Composable fun BankScreen(vm:MaliViewModel){
 val ctx=LocalContext.current
 var permissionTick by remember{mutableIntStateOf(0)}
 val owner=androidx.activity.compose.LocalActivity.current as? androidx.lifecycle.LifecycleOwner
 DisposableEffect(owner){val observer=androidx.lifecycle.LifecycleEventObserver{_,event->if(event==androidx.lifecycle.Lifecycle.Event.ON_RESUME)permissionTick++};owner?.lifecycle?.addObserver(observer);onDispose{owner?.lifecycle?.removeObserver(observer)}}
 val read=remember(permissionTick){ctx.checkSelfPermission(Manifest.permission.READ_SMS)==PackageManager.PERMISSION_GRANTED}
 val receive=remember(permissionTick){ctx.checkSelfPermission(Manifest.permission.RECEIVE_SMS)==PackageManager.PERMISSION_GRANTED}
 val launcher=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){result->permissionTick++;vm.updateSmsEnabled(result.values.any{it}||ctx.checkSelfPermission(Manifest.permission.READ_SMS)==PackageManager.PERMISSION_GRANTED||ctx.checkSelfPermission(Manifest.permission.RECEIVE_SMS)==PackageManager.PERMISSION_GRANTED)}
 var senderEditor by remember{mutableStateOf<BankSender?>(null)}
 var adding by remember{mutableStateOf(false)}
 var reviewing by remember{mutableStateOf<BankEvent?>(null)}
 var creatingAccount by remember{mutableStateOf<BankEvent?>(null)}
 var date by rememberSaveable{mutableStateOf(LocalDate.now().minusDays(29).toString())}
 var endDate by rememberSaveable{mutableStateOf(LocalDate.now().toString())}
 var custom by rememberSaveable{mutableStateOf(false)}
 var period by rememberSaveable{mutableStateOf("30")}
 var section by rememberSaveable{mutableStateOf("IMPORT")}
 LaunchedEffect(vm.bankReviewRequest){if(vm.bankReviewRequest>0)section="REVIEW"}
 var reviewOnly by remember{mutableStateOf(false)}
 var reviewSearch by remember{mutableStateOf("")}
 var reviewReason by remember{mutableStateOf("")}
 var groupBinding by remember{mutableStateOf<List<BankEvent>?>(null)}
 var paste by remember{mutableStateOf(false)}
 var senderSearch by remember{mutableStateOf("")}
 var history by rememberSaveable{mutableStateOf(false)}
 var retention by remember{mutableStateOf(vm.retentionDays.toString())}
 val reviews=remember(vm.snapshot.sms){vm.snapshot.sms.filter{it.status=="REVIEW"}}
 Column(Modifier.fillMaxSize()){
  // Keep all four sections visible on narrow RTL screens. Each section starts at its top.
  Column(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=4.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){
   val sections=listOf("IMPORT" to vm.t("استيراد","Import"),"REVIEW" to (vm.t("استثناءات","Exceptions")+" ("+reviews.size+")"),"SETUP" to vm.t("المصادر","Sources"),"HISTORY" to vm.t("السجل والإعدادات","History & settings"))
   sections.chunked(2).forEach{pair->
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
     pair.forEach{(v,l)->FilterChip(selected=section==v,onClick={section=v},label={Text(l,maxLines=2)},modifier=Modifier.weight(1f).heightIn(min=48.dp).testTag("bankSection-"+v))}
    }
   }
  }
  key(section){
  LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("bankList"),contentPadding=PaddingValues(18.dp,8.dp,18.dp,32.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
  if(vm.smsIssue.isNotBlank())item{Surface(color=MaterialTheme.colorScheme.errorContainer,shape=RoundedCornerShape(16.dp)){Column(Modifier.fillMaxWidth().padding(14.dp)){
   Text(vm.smsIssue,color=MaterialTheme.colorScheme.onErrorContainer)
   if(!read)TextButton(onClick={ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+ctx.packageName)))}){Text(vm.t("فتح معلومات التطبيق","Open app info"))}
   TextButton(onClick=vm::clearSmsIssue){Text(vm.t("إغلاق التنبيه","Dismiss"))}
  }}}
  if(section=="IMPORT")item{
   Surface(shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.primaryContainer){
    Column(Modifier.fillMaxWidth().padding(18.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
     Row(verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.Shield,null);Spacer(Modifier.width(10.dp));Text(vm.t("رسائلي البنكية","Bank messages"),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)}
     Text(vm.t("لا يقرأ مالي رسائلك إلا بعد موافقتك. يستبعد المرسلين غير المعتمدين ورموز التحقق قبل الحفظ. يمكن انتحال اسم المرسل، لذا راجع الحركات.","Mali reads SMS only with your permission. Unapproved senders and verification codes are rejected before storage. Sender names may be spoofed; review transactions."))
     Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(vm.t("تفعيل قراءة الرسائل","Enable bank SMS"),modifier=Modifier.weight(1f));Switch(vm.smsEnabled,onCheckedChange={if(it){if(read||receive)vm.updateSmsEnabled(true)else launcher.launch(arrayOf(Manifest.permission.READ_SMS,Manifest.permission.RECEIVE_SMS))}else vm.updateSmsEnabled(false)},enabled=!vm.busy,modifier=Modifier.testTag("smsOptIn"))}
     Text(vm.t("الاستيراد: ","Import: ")+(if(read)vm.t("مسموح","allowed")else vm.t("غير مسموح","not allowed"))+" • "+vm.t("الاستقبال: ","Receive: ")+(if(receive)vm.t("مسموح","allowed")else vm.t("غير مسموح","not allowed")),style=MaterialTheme.typography.bodySmall)
     if(!read||!receive)OutlinedButton(onClick={launcher.launch(arrayOf(Manifest.permission.READ_SMS,Manifest.permission.RECEIVE_SMS))},enabled=!vm.busy){Text(vm.t("طلب الصلاحيات","Request permissions"))}
     if(!read)TextButton(onClick={ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+ctx.packageName)))}){Text(vm.t("إعدادات إذن الرسائل","SMS permission settings"))}
    }
   }
  }
  if(section=="SETUP"){
  item{NotificationSourcePanel(vm,permissionTick)}
  item{Row(verticalAlignment=Alignment.CenterVertically){Text(vm.t("المرسلون المعتمدون","Approved senders"),style=MaterialTheme.typography.titleMedium,modifier=Modifier.weight(1f));IconButton(onClick={senderEditor=null;adding=true}){Icon(Icons.Default.Add,vm.t("إضافة مرسل","Add sender"))}}}
  if(vm.snapshot.senders.isEmpty())item{Text(vm.t("أضف اسم المرسل كما يظهر في الرسالة تمامًا.","Add the sender exactly as shown in the message."),color=MaterialTheme.colorScheme.onSurfaceVariant)}
  item{
   Text(vm.t("مرسلون مقترحون في فلسطين","Suggested senders in Palestine"),style=MaterialTheme.typography.titleSmall)
   Text(vm.t("تحقق من اسم المرسل في هاتفك واربط الحساب ثم احفظ. لا تُعتمد الاقتراحات تلقائيًا.","Verify the sender on your phone, link an account, then save. Suggestions are not enabled automatically."),style=MaterialTheme.typography.bodySmall)
   Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(6.dp)){
    listOf("BOP" to vm.t("بنك فلسطين","Bank of Palestine"),"Jawwal Pay" to vm.t("جوال باي","Jawwal Pay")).forEach{(address,label)->
     val already=vm.snapshot.senders.any{BankParser.sender(it.address)==BankParser.sender(address)}
     OutlinedButton(onClick={senderEditor=BankSender(BankParser.sender(address),address,null,null,false);adding=true},enabled=!already&&!vm.busy,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("senderPreset-"+address)){Text(label+" · "+address)}
    }
    OutlinedButton(onClick={senderEditor=null;adding=true},enabled=!vm.busy,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("senderPreset-PalPay")){Text(vm.t("بال باي · إدخال يدوي","PalPay · enter manually"))}
   }
  }
  items(vm.snapshot.senders.filter{it.channel=="SMS"},key={it.id}){s->
   Surface(shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.surface){Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically){
    Icon(Icons.Default.AccountBalance,null);Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)){Text(s.address,fontWeight=FontWeight.SemiBold);Text(vm.snapshot.accounts.firstOrNull{it.id==s.accountId}?.name?:vm.t("حساب غير مربوط","No linked account"),style=MaterialTheme.typography.bodySmall);Text(if(s.auto)vm.t("تسجيل تلقائي للعمليات الواضحة","Auto-post clear transactions")else vm.t("مراجعة يدوية","Manual review"),style=MaterialTheme.typography.labelSmall)}
    IconButton(onClick={senderEditor=s;adding=true}){Icon(Icons.Default.Edit,vm.t("تعديل","Edit"))}
    IconButton(onClick={vm.removeSender(s)},enabled=!vm.busy){Icon(Icons.Default.Delete,vm.t("إزالة","Remove"))}
   }}
  }
  item{OutlinedButton(onClick={vm.loadSenders()},enabled=read&&vm.smsEnabled&&!vm.busy,modifier=Modifier.fillMaxWidth()){Text(vm.t("اختيار من أسماء مرسلي الهاتف","Choose from phone senders"))}}
  if(vm.availableSenders.isNotEmpty())item{Column{Text(vm.t("الأسماء فقط، دون نص الرسائل","Sender names only, no message bodies"));OutlinedTextField(senderSearch,{senderSearch=it.take(100)},label={Text(vm.t("بحث عن المرسل","Find sender"))},singleLine=true,modifier=Modifier.fillMaxWidth());vm.availableSenders.filter{it.contains(senderSearch,true)}.take(30).forEach{s->TextButton(onClick={senderEditor=BankSender(BankParser.sender(s),s,null,null);adding=true}){Text(s)}};if(vm.availableSenders.size>30)Text(vm.t("أدخل الاسم يدويًا إن لم يظهر هنا","Enter the sender manually if not listed"))}}
  }
  if(section=="IMPORT"){
   item{Surface(shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surface){Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
    Text(vm.t("استيراد الرسائل القديمة","Import older messages"),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold)
    Text(vm.t("المرسلون المعتمدون: ","Approved senders: ")+vm.snapshot.senders.size)
    if(vm.snapshot.senders.isEmpty())Button(onClick={section="SETUP"},modifier=Modifier.fillMaxWidth()){Text(vm.t("أضف مرسلًا بنكيًا","Add bank sender"))}
    else OutlinedButton(onClick={section="SETUP"},modifier=Modifier.fillMaxWidth()){Text(vm.t("إدارة المرسلين","Manage senders"))}
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
     listOf("7" to vm.t("آخر أسبوع","7 days"),"30" to vm.t("آخر شهر","30 days"),"90" to vm.t("3 أشهر","90 days"),"CUSTOM" to vm.t("مخصص","Custom")).forEach{(v,l)->FilterChip(period==v,{period=v;custom=v=="CUSTOM";if(!custom){date=LocalDate.now().minusDays(v.toLong()-1).toString();endDate=LocalDate.now().toString()}},{Text(l)})}
    }
    Text(date+" — "+endDate,style=MaterialTheme.typography.bodySmall)
    if(custom){
     OutlinedButton(onClick={chooseSmsDate(ctx,date){date=it}},modifier=Modifier.fillMaxWidth()){Text(vm.t("من: ","From: ")+date)}
     OutlinedButton(onClick={chooseSmsDate(ctx,endDate){endDate=it}},modifier=Modifier.fillMaxWidth()){Text(vm.t("إلى: ","To: ")+endDate)}
    }
    Button(onClick={vm.previewImport(date,endDate)},enabled=read&&vm.snapshot.senders.any{it.enabled&&it.channel=="SMS"}&&!vm.busy,modifier=Modifier.fillMaxWidth().testTag("previewImport")){Text(vm.t("البحث عن الرسائل المالية","Find financial messages"))}
    if(!read)Text(vm.t("فعّل قراءة الرسائل أولًا لتتمكن من الاستيراد.","Enable reading first to import."),style=MaterialTheme.typography.bodySmall)
    if(vm.importScanning){LinearProgressIndicator(Modifier.fillMaxWidth());Text(vm.t("البحث عن العمليات المالية","Scanning financial messages"));TextButton(onClick=vm::stopImportWork){Text(vm.t("إلغاء البحث","Cancel scan"))}}
    vm.importProgress?.let{(done,total)->LinearProgressIndicator(progress={if(total==0)0f else done.toFloat()/total},modifier=Modifier.fillMaxWidth());Text("$done / $total");TextButton(onClick=vm::stopImportWork){Text(vm.t("إيقاف آمن","Stop safely"))}}
    if(vm.importResult.isNotBlank()){Text(vm.importResult);Button(onClick={section="REVIEW"},modifier=Modifier.fillMaxWidth()){Text(vm.t("انتقل إلى المراجعة","Open reviews"))}}
    OutlinedButton(onClick={paste=true},enabled=!vm.busy&&vm.snapshot.senders.isNotEmpty(),modifier=Modifier.fillMaxWidth()){Text(vm.t("إدخال رسالة مالية يدويًا","Paste a financial SMS manually"))}
    OutlinedButton(onClick={vm.processCapturedSms()},enabled=!vm.busy,modifier=Modifier.fillMaxWidth()){Text(vm.t("معالجة الوارد المشفر","Process encrypted inbox"))}
   }}}
  }
  if(section=="REVIEW"){
  item{if(vm.hidden)OutlinedButton(onClick=vm::toggleHidden,modifier=Modifier.fillMaxWidth()){Text(vm.t("إظهار المبالغ للمراجعة","Show amounts to review"))}}
  item{
   Row(verticalAlignment=Alignment.CenterVertically){Text(vm.t("مركز المراجعة","Review inbox"),style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f));Text(reviews.size.toString(),style=MaterialTheme.typography.labelMedium)}
   if(reviews.isEmpty())Text(vm.t("لا رسائل تحتاج مراجعة","Nothing to review"),color=MaterialTheme.colorScheme.onSurfaceVariant)
  }
  item{
   OutlinedTextField(reviewSearch,{reviewSearch=it.take(100)},label={Text(vm.t("بحث في الاستثناءات","Search exceptions"))},modifier=Modifier.fillMaxWidth(),singleLine=true)
   Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
    FilterChip(reviewReason=="",{reviewReason=""},{Text(vm.t("الكل","All"))})
    reviews.map{it.reason}.distinct().forEach{reason->FilterChip(reviewReason==reason,{reviewReason=reason},{Text(reasonLabel(vm,reason))},modifier=Modifier.heightIn(min=48.dp))}
   }
  }
  val groups=reviews.filter{it.reason=="account"}.mapNotNull{e->(e.body?.let{BankParsing.parse(e.sender,it)} as? BankResult.Candidate)?.let{p->Triple(e, p.amount.currency.name,p.suffix)}}.groupBy{(e,c,s)->listOf(e.sender,e.channel,c,s.orEmpty())}.values.filter{it.size>1}
  items(groups,key={g->"group:"+g.first().first.id}){group->
   val source=group.first().first
   Card(Modifier.fillMaxWidth()){Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
    Text(vm.t("ربط حساب لمجموعة عمليات","Link account for a group"),style=MaterialTheme.typography.titleMedium)
    Text((vm.snapshot.senders.firstOrNull{it.address.equals(source.sender,true)}?.packageName?:source.sender)+" • "+group.first().second+" • "+group.size)
    Button(onClick={groupBinding=group.map{it.first}},enabled=!vm.busy,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text(vm.t("ربط الحساب ومعالجة المجموعة","Link account and process group"))}
   }}
  }
  items(reviews.filter{(reviewReason.isEmpty()||it.reason==reviewReason)&&(reviewSearch.isBlank()||it.sender.contains(reviewSearch,true)||!vm.hidden&&it.body?.contains(reviewSearch,true)==true)}.sortedBy{it.received},key={it.id}){e->
   val p=remember(e.body){e.body?.let{BankParsing.parse(e.sender,it)} as? BankResult.Candidate}
   Surface(shape=RoundedCornerShape(18.dp),color=MaterialTheme.colorScheme.surface){Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
    Row{Text(if(e.channel=="NOTIFICATION")vm.snapshot.senders.firstOrNull{it.address.equals(e.sender,true)}?.packageName?:vm.t("إشعار بنكي","Bank notification") else e.sender,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));Text(p?.let{vm.amount(it.amount)}?:vm.t("غير مؤكد","Uncertain"))}
    if(!vm.hidden&&p!=null){Text(if(p.transfer)vm.t("تحويل","Transfer") else if(p.refund)vm.t("استرداد","Refund") else if(p.income)vm.t("دخل","Income") else vm.t("مصروف","Expense"),style=MaterialTheme.typography.labelMedium);if(p.merchant.isNotBlank())Text(p.merchant,style=MaterialTheme.typography.bodySmall)}
    Text(Instant.ofEpochMilli(e.received).atZone(ZoneId.systemDefault()).toLocalDate().toString(),style=MaterialTheme.typography.labelSmall)
    Text(vm.t("السبب: ","Reason: ")+reasonLabel(vm,e.reason),style=MaterialTheme.typography.bodySmall)
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Button(onClick={reviewing=e},enabled=!vm.busy){Text(vm.t("مراجعة","Review"))};OutlinedButton(onClick={vm.ignoreBank(e,false)},enabled=!vm.busy){Text(vm.t("تجاهل","Ignore"))}}
   }}
  }
  }
  if(section=="HISTORY"){
  item{Row(verticalAlignment=Alignment.CenterVertically){Text(vm.t("السجل","History"),style=MaterialTheme.typography.titleMedium,modifier=Modifier.weight(1f));TextButton(onClick={history=!history}){Text(if(history)vm.t("إخفاء","Hide")else vm.t("عرض","Show"))}}}
  if(history)items(vm.snapshot.sms.filter{it.status!="REVIEW"},key={it.id}){e->
   Column(Modifier.fillMaxWidth().padding(8.dp)){Text(e.sender+" • "+when(e.status){"POSTED"->vm.t("مسجلة","Posted");"DUPLICATE"->vm.t("مكررة","Duplicate");else->vm.t("متجاهلة","Ignored")});if(e.reason=="balance mismatch")Text(vm.t("اختلاف رصيد البنك والدفتر","Bank/ledger balance mismatch"),color=MaterialTheme.colorScheme.error);if(e.body!=null){Text(if(vm.hidden)"••••••" else e.body.orEmpty(),style=MaterialTheme.typography.bodySmall);TextButton(onClick={vm.redactBank(e)}){Text(vm.t("حذف النص دون الحركة","Delete text only"))}}}
  }
  item{
   HorizontalDivider();Text(vm.t("حزم القوالب الموقعة","Signed template packs"),style=MaterialTheme.typography.titleMedium)
   Text(vm.t("نسخة الحزمة: ","Pack version: ")+vm.templatePackVersion)
   OutlinedButton(onClick={vm.updateTemplatePack(date,endDate)},enabled=!vm.busy,modifier=Modifier.fillMaxWidth()){Text(vm.t("تحقق من حزمة جديدة","Check for new pack"))}
   TextButton(onClick=vm::disableTemplatePack,enabled=!vm.busy&&vm.templatePackVersion>0){Text(vm.t("استخدم القوالب المدمجة فقط","Use built-in templates only"))}
   Text(vm.t("إعادة التحليل للفترة المختارة في الاستيراد: ","Reprocess the selected import period: ")+date+" — "+endDate)
   OutlinedButton(onClick={vm.reprocessBank(date,endDate)},enabled=!vm.busy,modifier=Modifier.fillMaxWidth()){Text(vm.t("أعد تحليل الاستثناءات الموثقة","Reprocess verified exceptions"))}
  }
  item{HorizontalDivider();Text(vm.t("قواعد التعلم","Learned rules"),style=MaterialTheme.typography.titleMedium)}
  items(vm.snapshot.templates,key={"t"+it.id}){t->Row(verticalAlignment=Alignment.CenterVertically){Text(t.sender+" • "+t.category,modifier=Modifier.weight(1f));TextButton(onClick={vm.removeTemplate(t)}){Text(vm.t("إلغاء","Remove"))}}}
  items(vm.snapshot.rules,key={"r"+it.id}){r->Row(verticalAlignment=Alignment.CenterVertically){Text(r.label,modifier=Modifier.weight(1f));TextButton(onClick={vm.removeRule(r)}){Text(vm.t("إلغاء","Remove"))}}}
  item{OutlinedTextField(retention,{retention=it.filter(Char::isDigit).take(4)},label={Text(vm.t("أيام حفظ نصوص العمليات","Days to retain posted texts"))},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true,modifier=Modifier.fillMaxWidth());TextButton(onClick={retention.toIntOrNull()?.let(vm::setRetention)},enabled=retention.toIntOrNull() in 1..3650){Text(vm.t("حفظ مدة الاحتفاظ","Save retention"))}}
  }
  }
  }
 }
 groupBinding?.let{group->
  val p=group.firstOrNull()?.let{e->e.body?.let{BankParsing.parse(e.sender,it)}} as? BankResult.Candidate
  var account by remember(group){mutableStateOf(vm.snapshot.accounts.filter{it.currency==p?.amount?.currency?.name}.singleOrNull()?.id.orEmpty())}
  AlertDialog(onDismissRequest={groupBinding=null},title={Text(vm.t("ربط المجموعة","Link group"))},text={Column(Modifier.verticalScroll(rememberScrollState())){
   Text(vm.t("اختر حسابًا مطابقًا. تُسجّل العمليات الواضحة فقط.","Choose a matching account. Only clear transactions will be posted."))
   vm.snapshot.accounts.filter{it.currency==p?.amount?.currency?.name}.forEach{a->Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable{account=a.id},verticalAlignment=Alignment.CenterVertically){RadioButton(account==a.id,onClick=null);Text(a.name+" • "+a.currency)}}
   if(vm.snapshot.accounts.none{it.currency==p?.amount?.currency?.name})Text(vm.t("أنشئ حسابًا بهذه العملة أولًا.","Create an account with this currency first."))
  }},confirmButton={TextButton(onClick={vm.bindExceptionGroup(group.map{it.id}.toSet(),account){groupBinding=null}},enabled=account.isNotBlank()&&!vm.busy){Text(vm.t("ربط ومعالجة","Link and process"))}},dismissButton={TextButton(onClick={groupBinding=null}){Text(vm.t("إلغاء","Cancel"))}})
 }
 if(paste)PasteSmsDialog(vm){paste=false}
 if(adding)SenderDialog(vm,senderEditor){adding=false}
 reviewing?.let{e->
  val p=e.body?.let{BankParsing.parse(e.sender,it)} as? BankResult.Candidate
  when{
   e.body?.let(BankParser::isExceptional)==true->AlertDialog(onDismissRequest={reviewing=null},title={Text(vm.t("عملية غير مكتملة","Uncompleted transaction"))},text={Text(vm.t("لا يمكن تسجيل عملية ملغاة أو معلقة أو مرفوضة كمصروف أو دخل.","Cancelled, pending or declined transactions cannot be posted."))},confirmButton={TextButton(onClick={vm.ignoreBank(e,false);reviewing=null}){Text(vm.t("إغلاق دون تسجيل","Dismiss without posting"))}},dismissButton={TextButton(onClick={reviewing=null}){Text(vm.t("رجوع","Back"))}})
   p!=null&&p.transfer&&vm.snapshot.accounts.none{it.currency==p.amount.currency.name}->CreateBankAccountDialog(vm,e){reviewing=null}
   p!=null&&p.transfer->TransferReview(vm,e){reviewing=null}
   p!=null&&p.refund->RefundReview(vm,e){reviewing=null}
   vm.snapshot.accounts.isEmpty()&&p!=null->{CreateBankAccountDialog(vm,e){reviewing=null}}
   vm.snapshot.accounts.isEmpty()->AlertDialog(onDismissRequest={reviewing=null},title={Text(vm.t("أضف حسابًا أولًا","Add an account first"))},text={Text(vm.t("تعذر تحديد العملة. أضف الحساب من تبويب الحسابات.","Currency is uncertain. Add an account in Accounts."))},confirmButton={TextButton(onClick={reviewing=null}){Text(vm.t("إغلاق","Close"))}})
   else->ReviewDialog(vm,e,{reviewing=null;creatingAccount=e}){reviewing=null}
  }
 }
 creatingAccount?.let{e->CreateBankAccountDialog(vm,e){creatingAccount=null}}
 vm.importPreview?.takeIf{vm.importProgress==null}?.let{batch->AlertDialog(onDismissRequest=vm::cancelImport,title={Text(vm.t("معاينة الاستيراد","Import preview"))},text={Column{Text(vm.t("الرسائل المطابقة: ","Matching messages: ")+batch.matched+vm.t("\nالمؤهلة للتحليل الذكي: ","\nEligible: ")+batch.messages.size+vm.t("\nمستوردة سابقًا: ","\nAlready imported: ")+batch.duplicates+vm.t("\nغير المالية أو المستبعدة: ","\nExcluded: ")+batch.skipped+if(batch.truncated)vm.t("\nالفترة كبيرة؛ اختر فترة أقصر قبل الاستيراد.","\nRange too large; choose a shorter period before importing.")else if(batch.manual)vm.t("\nالإدخال اليدوي يحتاج مراجعة. تحقق أنه ليس مسجلًا مسبقًا.","\nManual entry requires review. Check that it is not already recorded.")else "");if(!batch.manual){Row(verticalAlignment=Alignment.CenterVertically){Checkbox(reviewOnly,{reviewOnly=it});Text(vm.t("مراجعة فقط (اختياري)","Review only (optional)"))};Text(vm.t("تُسجّل العمليات الواضحة تلقائيًا.","Clear transactions are posted automatically."))};if(batch.failed>0)Text(vm.t("تعذر قراءة: ","Unreadable: ")+batch.failed)}},confirmButton={TextButton(onClick={vm.applyImport(reviewOnly);section="IMPORT"},enabled=!vm.busy&&!batch.truncated&&batch.messages.isNotEmpty()){Text(vm.t("استيراد","Import"))}},dismissButton={TextButton(onClick=vm::cancelImport){Text(vm.t("إلغاء","Cancel"))}})}
}
@Composable private fun reasonLabel(vm:MaliViewModel,reason:String)=when(reason){
 "account"->vm.t("ربط الحساب","Link account")
 "currency"->vm.t("عملة مختلفة","Currency mismatch")
 "account suffix"->vm.t("رقم الحساب غير مطابق","Account suffix mismatch")
 "fee review"->vm.t("مراجعة العمولة","Review fee")
 "reference missing"->vm.t("لا مرجع مؤكد","Reference missing")
 "confirm template","ready"->vm.t("حركة تنتظر التسجيل","Transaction awaits posting")
 "transfer pair"->vm.t("تحويل ينتظر المطابقة","Transfer awaits matching")
 "refund"->vm.t("استرداد يحتاج ربطًا بالمصروف","Refund needs original expense")
 "possible duplicate"->vm.t("تكرار محتمل","Possible duplicate")
 "reference conflict"->vm.t("تعارض مرجع العملية","Conflicting reference")
 "pattern paused"->vm.t("نمط معلّق بعد تصحيح سابق","Pattern paused after correction")
 else->vm.t("الحقول أو نوع العملية غير مؤكدة","Uncertain fields or transaction type")
}
@Composable private fun SenderDialog(vm:MaliViewModel,s:BankSender?,close:()->Unit){
 val existing=s!=null&&vm.snapshot.senders.any{it.id==s.id}
 var address by remember{mutableStateOf(s?.address.orEmpty())};var account by remember{mutableStateOf(s?.accountId.orEmpty())};var suffix by remember{mutableStateOf(s?.suffix.orEmpty())};var auto by remember{mutableStateOf(s?.auto?:false)}
 AlertDialog(onDismissRequest=close,title={Text(vm.t("ربط مرسل بنكي","Link bank sender"))},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
  OutlinedTextField(address,{address=it.take(100)},label={Text(vm.t("الاسم أو الرقم كما يظهر","Exact sender name or number"))},enabled=!existing,singleLine=true,modifier=Modifier.testTag("senderAddress"))
  Text(vm.t("الحساب المرتبط (اختياري)","Linked account (optional)"))
  Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){FilterChip(account.isBlank(),{account=""},{Text(vm.t("لاحقًا","Later"))});vm.snapshot.accounts.forEach{a->FilterChip(account==a.id,{account=a.id;if(!existing)auto=true},{Text(a.name+" "+a.currency)})}}
  OutlinedTextField(suffix,{suffix=it.filter(Char::isDigit).take(4)},label={Text(vm.t("آخر 4 أرقام (اختياري)","Last 4 digits (optional)"))},enabled=!existing,singleLine=true)
  Row(verticalAlignment=Alignment.CenterVertically){Text(vm.t("تسجيل العمليات الواضحة تلقائيًا","Auto-post clear transactions"),modifier=Modifier.weight(1f));Switch(auto,{auto=it},modifier=Modifier.testTag("senderAuto"))}
 }},confirmButton={TextButton(onClick={vm.saveSender(address,account.ifBlank{null},suffix,auto,if(existing)s?.id else null,onSaved=close)},enabled=address.isNotBlank()&&(suffix.isBlank()||suffix.length==4)&&!vm.busy){Text(vm.t("حفظ","Save"))}},dismissButton={TextButton(onClick=close){Text(vm.t("إلغاء","Cancel"))}})
}
@Composable private fun ReviewDialog(vm:MaliViewModel,e:BankEvent,createAccount:()->Unit,close:()->Unit){
 val parsed=remember(e){e.body?.let{BankParsing.parse(e.sender,it)} as? BankResult.Candidate}
 val linked=parsed?.let{BankEngine.mapping(vm.snapshot,e.sender,it,e.channel)}?.accountId
 var account by remember{mutableStateOf(linked?:vm.snapshot.accounts.firstOrNull{it.currency==parsed?.amount?.currency?.name}?.id?:vm.snapshot.accounts.firstOrNull()?.id.orEmpty())}
 var amount by remember{mutableStateOf(parsed?.amount?.let{BigDecimal.valueOf(it.minor,it.currency.scale).toPlainString()}.orEmpty())}
 var income by remember{mutableStateOf(parsed?.income?:false)}
 var title by remember{mutableStateOf(parsed?.merchant?.ifBlank{e.sender}?:e.sender)}
 var category by remember{mutableStateOf("")}
 var categoryEdited by remember{mutableStateOf(false)}
 LaunchedEffect(e.id){val suggested=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default){BankEngine.suggestedCategory(vm.snapshot,e,parsed)};if(!categoryEdited)category=suggested}
 var learn by remember{mutableStateOf(false)}
 var reveal by remember{mutableStateOf(false)}
 var opening by remember{mutableStateOf(false)}
 var feeMode by remember{mutableStateOf<FeeMode?>(null)}
 var rememberFee by remember{mutableStateOf(true)}
 val a=vm.snapshot.accounts.firstOrNull{it.id==account}?:return
 val validAmount=runCatching{Money.parse(amount,Currency.valueOf(a.currency)).minor>0}.getOrDefault(false)
 AlertDialog(onDismissRequest=close,title={Text(vm.t("مراجعة الحركة","Review transaction"))},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
  Text(e.sender,fontWeight=FontWeight.SemiBold)
  if(e.reason=="possible duplicate")Text(vm.t("قد تكون الحركة مكررة. تحقق من السجل قبل التأكيد.","Possible duplicate. Check the ledger before confirming."),color=MaterialTheme.colorScheme.error)
  if(!vm.hidden&&reveal)Text(e.body.orEmpty(),style=MaterialTheme.typography.bodySmall)
  TextButton(onClick={reveal=!reveal},enabled=!vm.hidden){Text(if(reveal)vm.t("إخفاء النص","Hide text")else vm.t("عرض نص الرسالة","Show SMS text"))}
  if(vm.hidden){Text(vm.t("الأرقام مخفية.","Amounts are hidden."));OutlinedButton(onClick=vm::toggleHidden,modifier=Modifier.fillMaxWidth()){Text(vm.t("إظهار المبالغ","Show amounts"))};return@Column}
  Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){vm.snapshot.accounts.filter{parsed==null||it.currency==parsed.amount.currency.name}.forEach{x->FilterChip(account==x.id,{account=x.id;opening=false},{Text(x.name+" "+x.currency)})}}
  if(parsed!=null&&linked==null)TextButton(onClick=createAccount){Text(vm.t("إنشاء حساب مقترح من الرسالة","Create suggested account from SMS"))}
  Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){FilterChip(!income,{income=false},{Text(vm.t("مصروف","Expense"))});FilterChip(income,{income=true},{Text(vm.t("دخل","Income"))})}
  OutlinedTextField(amount,{amount=it.take(40)},label={Text(vm.t("المبلغ ","Amount ")+a.currency)},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
  OutlinedTextField(title,{title=it.take(150)},label={Text(vm.t("الوصف","Description"))},singleLine=true)
  OutlinedTextField(category,{categoryEdited=true;category=it.take(100)},label={Text(vm.t("التصنيف","Category"))},singleLine=true)
  parsed?.balance?.let{b->
   Text(vm.t("رصيد الرسالة: ","Bank-reported balance: ")+b.format())
   Text(vm.t("رصيد الدفتر الحالي: ","Current ledger balance: ")+vm.snapshot.balance(a).format(),style=MaterialTheme.typography.bodySmall)
   Text(vm.t("لا يعدّل مالي الرصيد تلقائيًا؛ قد يختلف بسبب التاريخ أو الحجز.","Mali never overwrites the balance; date and pending holds can differ."),style=MaterialTheme.typography.bodySmall)
  }
  if(parsed?.balance!=null&&parsed.fee==null&&vm.snapshot.entries.none{it.accountId==a.id||it.otherId==a.id})Row(verticalAlignment=Alignment.CenterVertically){Text(vm.t("اقتراح رصيد افتتاحي من رصيد الرسالة (أؤكد صحته)","Infer opening balance from SMS (I confirm it)"),modifier=Modifier.weight(1f));Checkbox(opening,{opening=it})}
  parsed?.fee?.let{fee->
   Text(vm.t("العمولة: ","Fee: ")+fee.format())
   FeeModePicker(vm,feeMode,{feeMode=it})
   Row(verticalAlignment=Alignment.CenterVertically){Checkbox(rememberFee,{rememberFee=it});Text(vm.t("تذكّر لهذا الحساب ونوع العملية","Remember for this account and transaction kind"))}
  }
  Row(verticalAlignment=Alignment.CenterVertically){Text(vm.t("تعلم التصنيف","Learn category"),modifier=Modifier.weight(1f));Checkbox(learn,{learn=it},enabled=parsed!=null)}
  TextButton(onClick={vm.ignoreBank(e,true);close()}){Text(vm.t("تجاهل وتعلّم النمط","Ignore and learn pattern"))}
 }},confirmButton={TextButton(onClick={vm.confirmBank(e,a,amount,income,title,category,learn,opening,feeMode,rememberFee,onSaved=close)},enabled=!vm.hidden&&validAmount&&title.isNotBlank()&&!vm.busy&&(parsed==null||a.currency==parsed.amount.currency.name)&&(parsed?.fee==null||feeMode!=null&&income==parsed.income&&runCatching{Money.parse(amount,Currency.valueOf(a.currency))==parsed.amount&&FeeSemantics.principal(parsed.amount.minor,checkNotNull(parsed.fee).minor,income,checkNotNull(feeMode))>0}.getOrDefault(false))){Text(vm.t("تأكيد الحركة","Confirm transaction"))}},dismissButton={TextButton(onClick=close){Text(vm.t("إلغاء","Cancel"))}})
}

@Composable private fun CreateBankAccountDialog(vm:MaliViewModel,e:BankEvent,close:()->Unit){
 val parsed=e.body?.let{BankParsing.parse(e.sender,it)} as? BankResult.Candidate?:return
 var name by remember{mutableStateOf(e.sender+if(vm.hidden)"" else parsed.suffix?.let{" • "+it}.orEmpty())}
 var type by remember{mutableStateOf(if(BankParser.sender(e.sender)=="JAWWAL PAY")"WALLET" else "BANK")}
 AlertDialog(onDismissRequest=close,title={Text(vm.t("حساب مقترح","Suggested account"))},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
  Text(vm.t("استُخرجت العملة وآخر أرقام الحساب من الرسالة. تأكد من عدم وجود حساب مماثل.","Currency and suffix came from the message. Confirm you do not already have this account."))
  Text(parsed.amount.currency.name+if(vm.hidden)"" else parsed.suffix?.let{" • "+it}.orEmpty())
  OutlinedTextField(name,{name=it.take(100)},label={Text(vm.t("اسم الحساب","Account name"))},singleLine=true)
  Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){FilterChip(type=="BANK",{type="BANK"},{Text(vm.t("بنك","Bank"))});FilterChip(type=="WALLET",{type="WALLET"},{Text(vm.t("محفظة","Wallet"))})}
 }},confirmButton={TextButton(onClick={vm.createBankAccount(e,name,type);close()},enabled=name.isNotBlank()&&!vm.busy){Text(vm.t("إنشاء وربط","Create & link"))}},dismissButton={TextButton(onClick=close){Text(vm.t("إلغاء","Cancel"))}})
}
@Composable private fun FeeModePicker(vm:MaliViewModel,mode:FeeMode?,choose:(FeeMode)->Unit){
 Text(vm.t("كيف احتُسبت العمولة في المبلغ؟","How is the fee reflected in the amount?"))
 Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable{choose(FeeMode.SEPARATE)},verticalAlignment=Alignment.CenterVertically){RadioButton(mode==FeeMode.SEPARATE,onClick=null);Text(vm.t("المبلغ الأصلي والعمولة منفصلة","Principal plus separate fee"))}
 Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable{choose(FeeMode.INCLUDED)},verticalAlignment=Alignment.CenterVertically){RadioButton(mode==FeeMode.INCLUDED,onClick=null);Text(vm.t("المبلغ المعروض يشمل أثر العمولة","Displayed amount includes fee effect"))}
}
@Composable private fun TransferReview(vm:MaliViewModel,e:BankEvent,close:()->Unit){
 val parsed=e.body?.let{BankParsing.parse(e.sender,it)} as? BankResult.Candidate?:return
 val pair=remember(vm.snapshot,e.id){BankEngine.pair(vm.snapshot,e)}
 val mapped=BankEngine.mapping(vm.snapshot,e.sender,parsed,e.channel)
 val accounts=vm.snapshot.accounts.filter{it.currency==parsed.amount.currency.name}
 var learn by remember{mutableStateOf(false)}
 var external by remember{mutableStateOf(false)}
 var debitMode by remember{mutableStateOf<FeeMode?>(null)}
 var creditMode by remember{mutableStateOf<FeeMode?>(null)}
 var externalMode by remember{mutableStateOf<FeeMode?>(null)}
 var accountId by remember{mutableStateOf(mapped?.accountId?:accounts.singleOrNull()?.id.orEmpty())}
 var category by remember{mutableStateOf("")}
 var opening by remember{mutableStateOf(false)}
 val a=accounts.firstOrNull{it.id==accountId}
 val canOpen=a!=null&&parsed.balance!=null&&parsed.fee==null&&vm.snapshot.entries.none{it.accountId==a.id||it.otherId==a.id}
 AlertDialog(onDismissRequest=close,title={Text(vm.t("مراجعة التحويل","Review transfer"))},text={Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
  Text(vm.amount(parsed.amount),style=MaterialTheme.typography.headlineSmall)
  if(e.reason=="possible duplicate")Text(vm.t("قد تكون الحركة مكررة. تحقق من السجل قبل التأكيد.","Possible duplicate. Check the ledger before confirming."),color=MaterialTheme.colorScheme.error)
  Text(if(parsed.income)vm.t("تحويل وارد","Incoming transfer")else vm.t("تحويل صادر","Outgoing transfer"))
  if(!vm.hidden&&parsed.merchant.isNotBlank())Text(vm.t("الطرف الآخر: ","Counterparty: ")+parsed.merchant)
  parsed.balance?.let{Text(vm.t("الرصيد بعد العملية: ","Reported balance: ")+vm.amount(it))}
  parsed.fee?.let{Text(vm.t("العمولة: ","Fee: ")+vm.amount(it))}
  if(pair==null){
   Text(vm.t("لا توجد رسالة مقابلة مؤكدة. إن كان هذا تحويلًا لشخص آخر أو منه، يمكنك تسجيله كدخل أو مصروف. إن كان بين حساباتك، اتركه للمطابقة.","No confirmed matching message. If this transfer is to or from someone else, record it as income or expense. If it is between your own accounts, leave it for matching."))
   Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Checkbox(external,{external=it});Text(vm.t(if(parsed.income)"أؤكد أن التحويل من طرف خارجي ويعد دخلًا" else "أؤكد أن التحويل لطرف خارجي ويعد مصروفًا",if(parsed.income)"I confirm external income" else "I confirm external expense"))}
   if(external&&!vm.hidden){
    if(parsed.fee!=null)FeeModePicker(vm,externalMode,{externalMode=it})
    Text(vm.t("الحساب","Account"))
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){accounts.forEach{x->FilterChip(accountId==x.id,{accountId=x.id;opening=false},{Text(x.name)})}}
    if(accounts.isEmpty())Text(vm.t("أضف حسابًا بالعملة نفسها أولًا.","Add an account in the same currency first."))
    OutlinedTextField(category,{category=it.take(100)},label={Text(vm.t("التصنيف","Category"))},singleLine=true)
    if(canOpen)Row(verticalAlignment=Alignment.CenterVertically){Checkbox(opening,{opening=it});Text(vm.t("أؤكد اقتراح الرصيد الافتتاحي من الرسالة","Confirm inferred opening balance"))}
   }
  }else{
   Text(pair.debit.account.name+" → "+pair.credit.account.name)
   Text(vm.t("الخصم: ","Debit: ")+vm.amount(pair.debit.parsed.amount));Text(vm.t("الإيداع: ","Credit: ")+vm.amount(pair.credit.parsed.amount))
   pair.debit.parsed.fee?.let{Text(vm.t("عمولة الخصم: ","Debit fee: ")+vm.amount(it));FeeModePicker(vm,debitMode,{debitMode=it})}
   pair.credit.parsed.fee?.let{Text(vm.t("عمولة الإيداع: ","Credit fee: ")+vm.amount(it));FeeModePicker(vm,creditMode,{creditMode=it})}
   Text(vm.t("تطابق المرجع والاتجاه والحسابان. التحويل لا يضاف إلى إجمالي الدخل أو المصروف.","Reference, direction and accounts match. Transfer is excluded from income and expenses."))
   Row(verticalAlignment=Alignment.CenterVertically){Text(vm.t("اعتماد القالب للمطابقة المستقبلية","Approve templates for future matching"),modifier=Modifier.weight(1f));Checkbox(learn,{learn=it})}
  }
 }},confirmButton={TextButton(onClick={if(pair!=null)vm.confirmBankPair(pair,learn,debitMode,creditMode,close)else a?.let{vm.confirmExternalTransfer(e,it,category,opening&&canOpen,externalMode,close)}},enabled=(pair!=null&&(pair.debit.parsed.fee==null||debitMode!=null)&&(pair.credit.parsed.fee==null||creditMode!=null)||pair==null&&external&&a!=null&&(parsed.fee==null||externalMode!=null))&&!vm.hidden&&!vm.busy){Text(vm.t("تأكيد التحويل","Confirm transfer"))}},dismissButton={TextButton(onClick=close){Text(vm.t("لاحقًا","Later"))}})
}
@Composable private fun RefundReview(vm:MaliViewModel,e:BankEvent,close:()->Unit){
 val p=e.body?.let{BankParsing.parse(e.sender,it)} as? BankResult.Candidate?:return
 val mapped=BankEngine.mapping(vm.snapshot,e.sender,p,e.channel)
 val originals=vm.snapshot.activeEntries.filter{it.kind=="EXPENSE"&&it.currency==p.amount.currency.name&&it.groupId==null&&mapped?.accountId==it.accountId&&vm.snapshot.splits.none{s->s.entryId==it.id}&&
  java.math.BigInteger.valueOf(it.minor)-vm.snapshot.activeEntries.filter{r->r.kind=="REFUND"&&r.relatedId==it.id}.fold(java.math.BigInteger.ZERO){sum,r->sum+java.math.BigInteger.valueOf(r.minor)}>=java.math.BigInteger.valueOf(p.amount.minor)}
 val suggested=p.originalReference?.let{ref->mapped?.accountId?.let{accountId->vm.snapshot.sms.firstOrNull{it.referenceKey in setOf(BankParser.referenceId(e.sender,accountId,ref),BankParser.referenceId("ACCOUNT",accountId,ref))&&it.status=="POSTED"}?.entryId}}?.takeIf{id->originals.any{it.id==id}}
 var selected by remember{mutableStateOf(suggested.orEmpty())}
 var search by remember{mutableStateOf("")}
 AlertDialog(onDismissRequest=close,title={Text(vm.t("ربط الاسترداد بالمصروف","Link refund to expense"))},text={Column(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
  Text(vm.amount(p.amount),style=MaterialTheme.typography.titleLarge)
  Text(vm.t("اختر المصروف الأصلي. سيخفض الاسترداد صافي المصروف، وليس الدخل.","Choose the original expense. Refund reduces net expense, not income."))
  if(originals.isEmpty())Text(vm.t("لا يوجد مصروف مطابق قابل للاسترداد.","No eligible original expense."))
  OutlinedTextField(search,{search=it.take(100)},label={Text(vm.t("بحث عن المصروف","Find original expense"))},singleLine=true,modifier=Modifier.fillMaxWidth())
  originals.filter{search.isBlank()||it.title.contains(search,true)||it.category.contains(search,true)||java.time.Instant.ofEpochMilli(it.date).atZone(ZoneId.systemDefault()).toLocalDate().toString().contains(search)}.forEach{o->Row(Modifier.fillMaxWidth().clickable{selected=o.id},verticalAlignment=Alignment.CenterVertically){RadioButton(selected==o.id,onClick=null);Column(Modifier.weight(1f)){Text(o.title);Text(Instant.ofEpochMilli(o.date).atZone(ZoneId.systemDefault()).toLocalDate().toString(),style=MaterialTheme.typography.bodySmall);val used=vm.snapshot.activeEntries.filter{it.kind=="REFUND"&&it.relatedId==o.id}.sumOf{it.minor};Text(vm.t("المتبقي: ","Remaining: ")+vm.amount(Money(Currency.valueOf(o.currency),o.minor-used)),style=MaterialTheme.typography.bodySmall)}}}
 }},confirmButton={TextButton(onClick={originals.firstOrNull{it.id==selected}?.let{vm.confirmBankRefund(e,it,close)}},enabled=selected.isNotBlank()&&!vm.hidden&&!vm.busy){Text(vm.t("تأكيد الاسترداد","Confirm refund"))}},dismissButton={TextButton(onClick=close){Text(vm.t("إلغاء","Cancel"))}})
}

private fun chooseSmsDate(ctx:android.content.Context,current:String,onSelected:(String)->Unit){
 val day=runCatching{SmsImport.parseDate(current)}.getOrDefault(LocalDate.now())
 android.app.DatePickerDialog(ctx,{_,year,month,dayOfMonth->onSelected(LocalDate.of(year,month+1,dayOfMonth).toString())},day.year,day.monthValue-1,day.dayOfMonth).apply{
  datePicker.maxDate=System.currentTimeMillis()
 }.show()
}
@Composable private fun PasteSmsDialog(vm:MaliViewModel,close:()->Unit){
 val ctx=LocalContext.current
 val senders=vm.snapshot.senders.distinctBy{BankParser.sender(it.address)}
 var sender by remember{mutableStateOf(senders.firstOrNull()?.address.orEmpty())}
 var body by remember{mutableStateOf("")}
 var date by remember{mutableStateOf(LocalDate.now().toString())}
 AlertDialog(onDismissRequest=close,title={Text(vm.t("إدخال رسالة مالية","Paste a financial SMS"))},text={Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
  Text(vm.t("انسخ الرسالة المالية فقط من تطبيق الرسائل. لا تُدخل رموز التحقق أو كلمات المرور.","Copy only the financial SMS from Messages. Never paste verification codes or passwords."))
  Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){senders.forEach{s->FilterChip(sender==s.address,{sender=s.address},{Text(s.address)})}}
  OutlinedButton(onClick={chooseSmsDate(ctx,date){date=it}},modifier=Modifier.fillMaxWidth()){Text(vm.t("تاريخ الرسالة: ","Message date: ")+date)}
  OutlinedTextField(body,{body=it.take(4096)},label={Text(vm.t("نص الرسالة المالية","Financial SMS text"))},modifier=Modifier.fillMaxWidth(),minLines=3,maxLines=6)
  Text(vm.t("ستنتقل الرسالة إلى المعاينة ثم المراجعة، وليس التسجيل التلقائي.","The message goes to preview and review, not automatic posting."),style=MaterialTheme.typography.bodySmall)
 }},confirmButton={TextButton(onClick={vm.previewPastedSms(sender,body,date);body="";close()},enabled=sender.isNotBlank()&&body.isNotBlank()&&!vm.busy){Text(vm.t("معاينة","Preview"))}},dismissButton={TextButton(onClick={body="";close()}){Text(vm.t("إلغاء","Cancel"))}})
}
