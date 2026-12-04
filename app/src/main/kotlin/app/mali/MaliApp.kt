package app.mali
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.*
import androidx.compose.ui.graphics.vector.ImageVector
import app.mali.data.*
import app.mali.money.*
import app.mali.ledger.Kind
import app.mali.sms.ParseResult
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class Page{HOME,ACCOUNTS,MOVES,BUDGET,MORE,LAB,BANK,LEDGER,SECURITY,PLANNING,REPORTS,RECEIPTS,UPDATES,PEOPLE}
@Composable fun MaliApp(vm:MaliViewModel,documentActive:(Boolean)->Unit){
 MaliTheme(vm.theme,vm.palette,vm.fontStyle){
  CompositionLocalProvider(LocalLayoutDirection provides if(vm.arabic)LayoutDirection.Rtl else LayoutDirection.Ltr){
   Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background){
    if(!vm.configured&&!vm.onboardingDone)Onboarding(vm) else if(vm.locked)LockScreen(vm) else BoxWithConstraints(Modifier.fillMaxSize()){MainScreen(vm,documentActive,maxWidth>=720.dp)}
   }
  }
 }
}
@Composable private fun LockScreen(vm:MaliViewModel){
 var pin by remember{mutableStateOf("")};var confirm by remember{mutableStateOf("")}
 var recovery by remember{mutableStateOf(false)};var token by remember{mutableStateOf("")};var newPin by remember{mutableStateOf("")};var newConfirm by remember{mutableStateOf("")}
 val activity=androidx.activity.compose.LocalActivity.current as? MainActivity
 Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
  Icon(Icons.Default.AccountBalanceWallet,null,Modifier.size(60.dp),tint=MaterialTheme.colorScheme.primary)
  Text(vm.t("مالي","MALI"),style=MaterialTheme.typography.displaySmall,fontWeight=FontWeight.Bold)
  Text(vm.t("أموالك، على هاتفك فقط","Your money, on your device."),color=MaterialTheme.colorScheme.onSurfaceVariant)
  Spacer(Modifier.height(28.dp))
  Text(vm.t(if(vm.configured)"افتح خزنتك" else "أنشئ رمز الخزنة",if(vm.configured)"Unlock your vault" else "Create a vault PIN"),style=MaterialTheme.typography.titleLarge)
  OutlinedTextField(pin,{pin=it.filter(Char::isDigit).take(12)},modifier=Modifier.fillMaxWidth().testTag("pin"),label={Text(vm.t("رمز من 6 إلى 12 رقمًا","6–12 digit PIN"))},visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword),singleLine=true)
  if(!vm.configured)OutlinedTextField(confirm,{confirm=it.filter(Char::isDigit).take(12)},modifier=Modifier.fillMaxWidth().testTag("confirmPin"),label={Text(vm.t("تأكيد الرمز","Confirm PIN"))},visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword),singleLine=true)
  Spacer(Modifier.height(12.dp))
  Button(onClick={vm.unlock(pin,confirm);pin="";confirm=""},enabled=pin.length>=6&&!vm.busy,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("unlock")){Text(vm.t(if(vm.configured)"فتح" else "إنشاء خزنة",if(vm.configured)"Unlock" else "Create vault"))}
  if(vm.configured&&vm.biometricEnabled)OutlinedButton(onClick={activity?.unlockBiometric()},enabled=!vm.busy,modifier=Modifier.fillMaxWidth()){Text(vm.t("فتح بالبصمة","Unlock with biometrics"))}
  if(vm.configured&&vm.recoveryReady)TextButton(onClick={recovery=true},enabled=!vm.busy){Text(vm.t("نسيت الرمز","Forgot PIN"))}
  if(vm.busy)CircularProgressIndicator(Modifier.padding(12.dp))
  if(vm.message.isNotEmpty())Text(vm.message,color=MaterialTheme.colorScheme.error)
  Text(vm.t("مالي ","Mali ")+BuildConfig.VERSION_NAME+vm.t(" • خزنة محلية مشفرة"," • encrypted local vault"),style=MaterialTheme.typography.labelSmall,modifier=Modifier.padding(top=18.dp))
 }
 if(recovery)AlertDialog(onDismissRequest={recovery=false;token="";newPin="";newConfirm=""},title={Text(vm.t("استرداد الخزنة","Recover vault"))},text={Column(Modifier.verticalScroll(rememberScrollState())){
  OutlinedTextField(token,{token=it.take(43)},label={Text(vm.t("مفتاح الاسترداد","Recovery key"))},visualTransformation=PasswordVisualTransformation())
  OutlinedTextField(newPin,{newPin=it.filter(Char::isDigit).take(12)},label={Text(vm.t("رمز جديد","New PIN"))},visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword))
  OutlinedTextField(newConfirm,{newConfirm=it.filter(Char::isDigit).take(12)},label={Text(vm.t("تأكيد الرمز","Confirm PIN"))},visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword))
 }},confirmButton={TextButton(onClick={vm.recover(token,newPin,newConfirm);recovery=false;token="";newPin="";newConfirm=""},enabled=token.length==43&&newPin.length>=6&&newPin==newConfirm&&!vm.busy){Text(vm.t("استرداد","Recover"))}},dismissButton={TextButton(onClick={recovery=false;token="";newPin="";newConfirm=""}){Text(vm.t("إلغاء","Cancel"))}})
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun MainScreen(vm:MaliViewModel,documentActive:(Boolean)->Unit,wide:Boolean){
 var page by rememberSaveable{mutableStateOf(Page.HOME)}
 var origin by rememberSaveable{mutableStateOf(Page.HOME)}
 var dialog by remember{mutableStateOf("")}
 var entryKind by remember{mutableStateOf("EXPENSE")}
 val feedback=androidx.compose.ui.platform.LocalHapticFeedback.current
 val holder=rememberSaveableStateHolder()
 val items=listOf(Page.HOME to Icons.Default.Home,Page.MOVES to Icons.Default.ReceiptLong,Page.ACCOUNTS to Icons.Default.AccountBalanceWallet,Page.PEOPLE to Icons.Default.Person,Page.MORE to Icons.Default.MoreHoriz)
 val primary=items.map{it.first}
 fun navigate(target:Page){
  if(target==page)return
  if(target !in primary&&page in primary)origin=page
  page=target
  if(vm.haptics)feedback.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
 }
 fun back(){page=if(page !in primary)origin else Page.HOME}
 LaunchedEffect(vm.shortcut){when(vm.shortcut){"REVIEW"->{vm.openBankReviews();navigate(Page.BANK)};"BUDGET"->navigate(Page.BUDGET);"EXPENSE","INCOME","TRANSFER"->{navigate(Page.MOVES);entryKind=vm.shortcut;dialog=if(vm.snapshot.accounts.isEmpty())"account" else "entry"}};if(vm.shortcut.isNotBlank())vm.consumeShortcut()}
 fun label(p:Page)=when(p){Page.HOME->vm.t("الرئيسية","Home");Page.ACCOUNTS->vm.t("الحسابات","Accounts");Page.MOVES->vm.t("الحركات","Activity");Page.BUDGET->vm.t("الميزانية","Budget");Page.MORE->vm.t("المزيد","More");Page.LAB->vm.t("مختبر الرسائل","SMS lab");Page.BANK->vm.t("الرسائل","SMS");Page.LEDGER->vm.t("المحاسبة","Ledger");Page.SECURITY->vm.t("الأمان","Security");Page.PLANNING->vm.t("التخطيط","Planning");Page.REPORTS->vm.t("التقارير","Reports");Page.RECEIPTS->vm.t("الفواتير","Receipts");Page.UPDATES->vm.t("التحديثات","Updates");Page.PEOPLE->vm.t("الأشخاص","People")}
 val reviewCount=remember(vm.snapshot.sms){vm.snapshot.sms.count{it.status=="REVIEW"}}
 androidx.activity.compose.BackHandler(enabled=page!=Page.HOME&&dialog.isEmpty()){back()}
 val snack=remember{SnackbarHostState()}
 LaunchedEffect(vm.message){if(vm.message.isNotBlank()){snack.showSnackbar(vm.message);vm.clearMessage()}}
 Scaffold(containerColor=MaterialTheme.colorScheme.background,snackbarHost={SnackbarHost(snack)},
  topBar={TopAppBar(title={Column{Text(if(page==Page.HOME)vm.t("مالي","MALI")else label(page),fontWeight=FontWeight.Bold);if(page==Page.HOME)Text(vm.t("دفترك المالي الخاص","Your private ledger"),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}},
   navigationIcon={if(page !in primary)IconButton(onClick={back()},modifier=Modifier.testTag("navBack")){Icon(Icons.AutoMirrored.Filled.ArrowBack,vm.t("رجوع","Back"))}},
   colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.background),actions={
   IconButton(onClick={vm.toggleHidden()},modifier=Modifier.testTag("eye")){Icon(if(vm.hidden)Icons.Default.VisibilityOff else Icons.Default.Visibility,vm.t(if(vm.hidden)"إظهار المبالغ" else "إخفاء المبالغ",if(vm.hidden)"Show amounts" else "Hide amounts"))}
   IconButton(onClick={vm.lock()}){Icon(Icons.Default.Lock,vm.t("قفل","Lock"))}
  })},
  bottomBar={if(!wide)NavigationBar(containerColor=MaterialTheme.colorScheme.surface,tonalElevation=2.dp){items.forEach{(p,icon)->NavigationBarItem(selected=page==p||(page !in primary&&origin==p),onClick={navigate(p)},icon={
   if(p==Page.MORE&&reviewCount>0)BadgedBox(badge={Badge{Text(if(reviewCount>99)"99+" else reviewCount.toString())}}){Icon(icon,null)} else Icon(icon,null)
  },label={Text(label(p),maxLines=1)},modifier=Modifier.testTag("nav-"+p.name))}}},
  floatingActionButton={if(page in listOf(Page.MOVES,Page.ACCOUNTS,Page.BUDGET))ExtendedFloatingActionButton(onClick={dialog=when(page){Page.ACCOUNTS->"account";Page.BUDGET->"budget";else->if(vm.snapshot.accounts.isEmpty())"account" else "entry"}},icon={Icon(Icons.Default.Add,null)},text={Text(when(page){Page.ACCOUNTS->vm.t("حساب","Account");Page.BUDGET->vm.t("ميزانية","Budget");else->vm.t("إضافة","Add")})})}
 ){padding->
  Row(Modifier.fillMaxSize().padding(padding)){
   if(wide)NavigationRail(containerColor=MaterialTheme.colorScheme.surface){items.forEach{(p,ic)->NavigationRailItem(selected=page==p||page !in primary&&origin==p,onClick={navigate(p)},icon={if(p==Page.MORE&&reviewCount>0)BadgedBox(badge={Badge{Text(if(reviewCount>99)"99+" else reviewCount.toString())}}){Icon(ic,null)}else Icon(ic,null)},label={Text(label(p))},modifier=Modifier.testTag("nav-"+p.name))}}
   Box(Modifier.weight(1f).fillMaxHeight(),contentAlignment=Alignment.TopCenter){
    Box(Modifier.widthIn(max=900.dp).fillMaxSize()){
     AnimatedContent(targetState=page,transitionSpec={
      if(vm.reduceMotion)EnterTransition.None togetherWith ExitTransition.None
      else (fadeIn(androidx.compose.animation.core.tween(180))+slideInVertically(androidx.compose.animation.core.tween(180)){it/40}) togetherWith fadeOut(androidx.compose.animation.core.tween(100))
     },label="destination"){target->
      holder.SaveableStateProvider(target.name){
       when(target){
        Page.HOME->Home(vm,{navigate(Page.ACCOUNTS)},{navigate(Page.MOVES)},{dialog="account"},{dialog="entry"},bank={vm.openBankReviews();navigate(Page.BANK)},planning={navigate(Page.PLANNING)},reports={navigate(Page.REPORTS)},budget={navigate(Page.BUDGET)})
        Page.ACCOUNTS->AccountList(vm)
        Page.MOVES->ActivityList(vm)
        Page.BUDGET->BudgetList(vm)
        Page.MORE->Settings(vm,{navigate(Page.LAB)},{navigate(Page.BANK)},{navigate(Page.LEDGER)},{navigate(Page.SECURITY)},{navigate(Page.PLANNING)},{navigate(Page.REPORTS)},{navigate(Page.RECEIPTS)},{navigate(Page.BUDGET)},{navigate(Page.UPDATES)},documentActive,{navigate(Page.PEOPLE)})
        Page.BANK->BankScreen(vm)
        Page.LEDGER->LedgerScreen(vm,documentActive)
        Page.SECURITY->SecurityScreen(vm)
        Page.PLANNING->PlanningScreen(vm)
        Page.REPORTS->ReportScreen(vm,documentActive)
        Page.RECEIPTS->ReceiptScreen(vm,documentActive)
        Page.LAB->SmsLab(vm)
        Page.UPDATES->UpdateScreen(vm,documentActive)
        Page.PEOPLE->PeopleScreen(vm)
       }
      }
     }
     if(vm.busy)LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
    }
   }
  }
 }
 if(dialog=="account")AccountDialog(vm){dialog=""}
 if(dialog=="entry")EntryDialog(vm,entryKind){dialog="";entryKind="EXPENSE"}
 if(dialog=="budget")BudgetDialog(vm){dialog=""}
 vm.restorePreview?.let{p->AlertDialog(onDismissRequest={vm.dismissRestore()},title={Text(vm.t("استعادة النسخة المشفرة","Restore encrypted backup"))},text={Text(vm.t("تم التحقق من النسخة. الحسابات: ","Backup verified. Accounts: ")+p.accounts.size+vm.t("، الحركات: ",", transactions: ")+p.entries.size+vm.t(". اختر الدمج دون تكرار أو الاستبدال الكامل. التعارضات توقف الدمج.",". Merge without duplicates or replace all data. Conflicts stop the merge."))},confirmButton={Row{TextButton(onClick={vm.restore(true)}){Text(vm.t("دمج","Merge"))};TextButton(onClick={vm.restore(false)}){Text(vm.t("استبدال","Replace"))}}},dismissButton={TextButton(onClick={vm.dismissRestore()}){Text(vm.t("إلغاء","Cancel"))}})}
}
@Composable private fun SectionTitle(title:String,action:String?=null,onClick:()->Unit={}){
 Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(title,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f));if(action!=null)TextButton(onClick=onClick){Text(action)}}
}
@Composable private fun Home(vm:MaliViewModel,accounts:()->Unit,moves:()->Unit,add:()->Unit,entry:()->Unit,preview:Snapshot?=null,bank:(()->Unit)?=null,planning:(()->Unit)?=null,reports:(()->Unit)?=null,budget:(()->Unit)?=null){
 val s=preview?:vm.snapshot
 fun display(m:Money)=if(preview!=null)m.format()else vm.amount(m)
 fun monthly(k:Kind,c:Currency)=if(preview==null)vm.monthlyTotal(k,c)else app.mali.ledger.Ledger.total(k,c,s.activeEntries.map{it.journal()})
 LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(start=18.dp,end=18.dp,top=12.dp,bottom=96.dp),verticalArrangement=Arrangement.spacedBy(if(vm.compact)8.dp else 16.dp)){
  vm.homeOrder.split(",").forEach{section->when(section){
  "balances"->{item{
   Surface(color=MaterialTheme.colorScheme.primary,contentColor=MaterialTheme.colorScheme.onPrimary,shape=RoundedCornerShape(28.dp)){
    Column(Modifier.fillMaxWidth().padding(22.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
     Row(verticalAlignment=Alignment.CenterVertically){Text(vm.t("أرصدتي","My balances"),style=MaterialTheme.typography.labelLarge,modifier=Modifier.weight(1f));Icon(Icons.Default.AccountBalanceWallet,null)}
     val currencies=s.accounts.map{Currency.valueOf(it.currency)}.distinct().ifEmpty{listOf(Currency.ILS)}
     currencies.forEachIndexed{index,c->
      val value=s.accounts.filter{it.currency==c.name}.fold(Money(c,0)){a,b->a+s.balance(b)}
      Text(display(value),style=if(index==0)MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold,modifier=Modifier.testTag("total-"+c.name))
     }
     HorizontalDivider(color=MaterialTheme.colorScheme.onPrimary.copy(alpha=.25f))
     Text(vm.t("هذا الشهر","This month"),style=MaterialTheme.typography.labelMedium)
     currencies.forEach{c->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
      Column{Text(vm.t("الدخل","Income"),style=MaterialTheme.typography.labelSmall);Text(display(monthly(Kind.INCOME,c)),fontWeight=FontWeight.SemiBold)}
      Column{Text(vm.t("المصروف","Expenses"),style=MaterialTheme.typography.labelSmall);Text(display(monthly(Kind.EXPENSE,c)),fontWeight=FontWeight.SemiBold)}
     }; if(monthly(Kind.UNCLASSIFIED_IN,c).minor!=0L||monthly(Kind.UNCLASSIFIED_OUT,c).minor!=0L) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
      Column{Text(vm.t("وارد غير مصنف","Unclassified in"),style=MaterialTheme.typography.labelSmall);Text(display(monthly(Kind.UNCLASSIFIED_IN,c)))}
      Column{Text(vm.t("صادر غير مصنف","Unclassified out"),style=MaterialTheme.typography.labelSmall);Text(display(monthly(Kind.UNCLASSIFIED_OUT,c)))}
     }}
    }
   }
  }
  item{Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){OutlinedButton(onClick=add,modifier=Modifier.weight(1f)){Icon(Icons.Default.Add,null);Text(vm.t("حساب جديد","New account"))};Button(onClick=if(s.accounts.isEmpty())add else entry,modifier=Modifier.weight(1f)){Icon(Icons.Default.Add,null);Text(vm.t("حركة","Transaction"))}}}
  }
  "accounts"->{
  if(preview==null&&bank!=null&&planning!=null&&reports!=null&&budget!=null)item{
   Surface(shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surface){Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
    Text(vm.t("وصول سريع","Quick access"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
     QuickAction(vm.t("الرسائل","SMS"),vm.t("مراجعة ","Review ")+s.sms.count{it.status=="REVIEW"},Icons.Default.Message,bank,Modifier.weight(1f))
     QuickAction(vm.t("التخطيط","Planning"),vm.t("أهداف وأقساط","Goals & bills"),Icons.Default.Event,planning,Modifier.weight(1f))
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
     QuickAction(vm.t("الميزانية","Budget"),vm.t("حدود الإنفاق","Spending limits"),Icons.Default.PieChart,budget,Modifier.weight(1f))
     QuickAction(vm.t("التقارير","Reports"),vm.t("تحليل مالي","Insights"),Icons.Default.BarChart,reports,Modifier.weight(1f))
    }
   }}
  }
  item{SectionTitle(vm.t("الحسابات","Accounts"),vm.t("عرض الكل","View all"),accounts)}
  if(s.accounts.isEmpty())item{Empty(vm.t("أضف حسابك الأول","Add your first account"),vm.t("ابدأ برصيدك الحالي دون أي اتصال بنكي.","Start with your current balance. No bank connection."))}
  items(s.accounts.take(4),key={it.id}){AccountRow(vm,it,preview)}
  }
  "activity"->{item{SectionTitle(vm.t("آخر الحركات","Recent activity"),vm.t("عرض الكل","View all"),moves)}
  if(s.activeEntries.isEmpty())item{Empty(vm.t("لا توجد حركات","No transactions yet"),vm.t("سجل دخلك ومصروفاتك محليًا.","Record income and expenses locally."))}
  items(s.activeEntries.take(5),key={it.id}){EntryRow(vm,it,preview)}
  }
  "privacy"->{item{Surface(shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.surfaceVariant){Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.Shield,null);Spacer(Modifier.width(12.dp));Text(vm.t("خزنة محلية مشفرة • الإنترنت للتحديثات فقط","Encrypted local vault • Internet for updates only"),style=MaterialTheme.typography.bodyMedium)}}}}
  }}
 }
}
@Composable private fun QuickAction(title:String,subtitle:String,icon:ImageVector,click:()->Unit,modifier:Modifier=Modifier){
 Surface(onClick=click,modifier=modifier.heightIn(min=92.dp),shape=RoundedCornerShape(18.dp),color=MaterialTheme.colorScheme.surfaceVariant){
  Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
   Icon(icon,null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(22.dp))
   Text(title,fontWeight=FontWeight.SemiBold,style=MaterialTheme.typography.titleSmall)
   Text(subtitle,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
  }
 }
}
@Composable private fun Empty(title:String,description:String){
 Column(Modifier.fillMaxWidth().padding(vertical=20.dp,horizontal=12.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(5.dp)){Icon(Icons.Default.AccountBalanceWallet,null,Modifier.size(32.dp),tint=MaterialTheme.colorScheme.primary);Text(title,fontWeight=FontWeight.SemiBold);Text(description,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
}
@Composable private fun AccountRow(vm:MaliViewModel,a:Account,preview:Snapshot?=null){
 var adjusting by remember(a.id){mutableStateOf(false)}
 Column {
 Row(Modifier.fillMaxWidth().padding(vertical=if(vm.compact)4.dp else 8.dp),verticalAlignment=Alignment.CenterVertically){
  Surface(shape=RoundedCornerShape(14.dp),color=MaterialTheme.colorScheme.primaryContainer){Icon(when(a.type){"BANK"->Icons.Default.AccountBalance;"DEBT"->Icons.Default.CreditCard;else->Icons.Default.AccountBalanceWallet},null,Modifier.padding(13.dp).size(24.dp))}
  Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)){Text(a.name,fontWeight=FontWeight.SemiBold);Text(a.currency+" • "+typeLabel(vm,a.type),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
  Text(if(preview!=null)preview.balance(a).format()else vm.amount(vm.snapshot.balance(a)),fontWeight=FontWeight.SemiBold,modifier=Modifier.testTag("balance-"+a.id))
 }
 if(preview==null)TextButton(onClick={adjusting=true},enabled=!vm.hidden&&!vm.busy){Text(vm.t("حدّث رصيدي الآن","Update my balance"))}
 }
 if(adjusting&&!vm.hidden)BalanceAdjustmentDialog(vm,a){adjusting=false}
}
@Composable private fun BalanceAdjustmentDialog(vm:MaliViewModel,a:Account,close:()->Unit){
 val expected=vm.snapshot.balance(a)
 val c=Currency.valueOf(a.currency)
 var raw by remember(a.id){mutableStateOf("")}
 val actual=runCatching{Money.parse(raw,c)}.getOrNull()
 val delta=actual?.let{runCatching{Math.subtractExact(it.minor,expected.minor)}.getOrNull()}
 var diagnosis by remember(a.id){mutableStateOf(BalanceDiagnosis(null,emptyList(),emptyList(),false))}
 LaunchedEffect(vm.snapshot,a.id,delta){val snapshot=vm.snapshot;diagnosis=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default){BalanceDiagnosis.inspect(snapshot,a,delta)}}
 val reviews=diagnosis.pending.size
 AlertDialog(onDismissRequest=close,title={Text(vm.t("حدّث رصيدي الآن","Update my balance"))},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
  Text(a.name);Text(vm.t("الرصيد المسجل: ","Recorded balance: ")+vm.amount(expected))
  OutlinedTextField(raw,{raw=it.take(40)},label={Text(vm.t("رصيدك الفعلي الآن","Actual balance now")+" "+a.currency)},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
  if(delta!=null){if(delta==0L)Text(vm.t("رصيدك مطابق","Balance matches"))else{Text(vm.t("فرق الرصيد: ","Difference: ")+vm.amount(Money(c,delta)),fontWeight=FontWeight.Bold);Text(vm.t("هذه تسوية مستقلة وليست دخلًا أو مصروفًا. راجع الحركات المفقودة أولًا، ويمكن حذف التسوية لاحقًا.","This is a separate adjustment, not income or expense. Review missing transactions first; the adjustment can be removed later."))}}
  diagnosis.anchor?.let{anchor->Text(vm.t("آخر رصيد ورد من البنك: ","Latest reported bank balance: ")+vm.amount(anchor.reported)+" • "+java.time.Instant.ofEpochMilli(anchor.date).atZone(ZoneId.systemDefault()).toLocalDate());Text(vm.t("رصيد الدفتر في ذلك الوقت: ","Ledger balance then: ")+vm.amount(anchor.recorded))}
  if(reviews>0){
   Text(vm.t("حركات مرتبطة بالحساب تحتاج مراجعة: ","Account movements needing review: ")+reviews)
   if(diagnosis.exactSingle.isNotEmpty())Text(vm.t("هناك حركة محتملة تساوي الفرق؛ تحقق منها قبل التسوية.","A possible movement equals the difference; verify it before adjusting."))
   if(diagnosis.pendingSumMatches)Text(vm.t("مجموع الحركات الواضحة المعلقة يساوي الفرق؛ ليس إثباتًا نهائيًا.","The clear pending movements sum to the difference; this is not proof."))
   diagnosis.pending.take(5).forEach{m->Text(Planning.day(Entry("preview",a.id,null,"UNCLASSIFIED_IN",a.currency,1L,"Preview","",m.date)).toString()+" • "+(m.signed?.let{vm.amount(it)}?:vm.t("غير واضح","Unclear")))}
   TextButton(onClick={vm.reprocessAccount(a.id)},enabled=!vm.busy){Text(vm.t("ابحث وأعد تحليل الحركات الموثقة","Search and reprocess verified movements"))}
  }
 }},confirmButton={TextButton(enabled=delta!=null&&!vm.busy,onClick={if(delta!=0L){vm.advanced{it.settleBalance(a.id,expected,checkNotNull(actual))}};close()}){Text(if(delta==0L)vm.t("تم","Done")else vm.t("سجّل التسوية","Record adjustment"))}},dismissButton={TextButton(onClick=close){Text(vm.t("لاحقًا","Later"))}})
}
private fun typeLabel(vm:MaliViewModel,type:String)=when(type){"BANK"->vm.t("بنك","Bank");"WALLET"->vm.t("محفظة","Wallet");"DEBT"->vm.t("التزام","Debt");else->vm.t("نقد","Cash")}
@Composable private fun AccountList(vm:MaliViewModel,preview:Snapshot?=null){
 val data=preview?:vm.snapshot
 LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(18.dp,12.dp,18.dp,96.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
  if(data.accounts.isEmpty())item{Empty(vm.t("لا حسابات بعد","No accounts"),vm.t("اضغط إضافة حساب.","Tap to add an account."))}
  items(data.accounts,key={it.id}){a->if(vm.accountCards)Surface(color=MaterialTheme.colorScheme.surface,shape=RoundedCornerShape(20.dp)){Box(Modifier.padding(if(vm.compact)8.dp else 14.dp)){AccountRow(vm,a,preview)}}else{AccountRow(vm,a,preview);HorizontalDivider()}}
 }
}
@Composable private fun EntryRow(vm:MaliViewModel,e:Entry,preview:Snapshot?=null){
 val data=preview?:vm.snapshot
 val income=e.kind in listOf(Kind.INCOME.name,Kind.REFUND.name,Kind.FX_IN.name,Kind.UNCLASSIFIED_IN.name,Kind.INTERNAL_TRANSFER_IN.name)
 val out=e.kind in listOf(Kind.EXPENSE.name,Kind.FX_OUT.name,Kind.UNCLASSIFIED_OUT.name,Kind.INTERNAL_TRANSFER_OUT.name)
 val kind=when(e.kind){"INCOME"->vm.t("دخل","Income");"EXPENSE"->vm.t("مصروف","Expense");"TRANSFER","FX_OUT","FX_IN","INTERNAL_TRANSFER_OUT","INTERNAL_TRANSFER_IN"->vm.t("تحويل","Transfer");"REFUND"->vm.t("استرداد","Refund");"UNCLASSIFIED_IN"->vm.t("وارد غير مصنف","Unclassified inflow");"UNCLASSIFIED_OUT"->vm.t("صادر غير مصنف","Unclassified outflow");"BALANCE_ADJUSTMENT"->vm.t("تسوية رصيد","Balance adjustment");else->vm.t("افتتاحي","Opening")}
 val d=Instant.ofEpochMilli(e.date).atZone(ZoneId.systemDefault()).toLocalDate().toString()
 Row(Modifier.fillMaxWidth().padding(vertical=if(vm.compact)4.dp else 8.dp),verticalAlignment=Alignment.CenterVertically){
  Surface(shape=RoundedCornerShape(12.dp),color=MaterialTheme.colorScheme.surfaceVariant){Icon(if(income)Icons.Default.SouthWest else if(out)Icons.Default.NorthEast else Icons.Default.SwapHoriz,null,Modifier.padding(12.dp).size(22.dp))}
  Spacer(Modifier.width(12.dp))
  Column(Modifier.weight(1f)){Text(e.title,fontWeight=FontWeight.Medium);Text(kind+" • "+(data.accounts.firstOrNull{it.id==e.accountId}?.name?:"")+" • "+d,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant);if(e.category.isNotBlank())Text(e.category,style=MaterialTheme.typography.labelSmall)}
  Text(if(vm.hidden&&preview==null)"••••" else (if(out)"−" else if(income)"+ " else "")+(if(preview!=null)Money(Currency.valueOf(e.currency),e.minor).format()else vm.amount(Money(Currency.valueOf(e.currency),e.minor))),fontWeight=FontWeight.SemiBold,color=if(income)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
 }
}
@Composable private fun ActivityList(vm:MaliViewModel,preview:Snapshot?=null){
 val data=preview?:vm.snapshot
 var search by rememberSaveable{mutableStateOf("")}
 var filter by rememberSaveable{mutableStateOf("ALL")}
 var grouping by rememberSaveable{mutableStateOf("DAY")}
 val entries=data.activeEntries.filter{(filter=="ALL"||it.kind==filter||filter=="TRANSFER"&&it.kind in setOf("FX_OUT","FX_IN","INTERNAL_TRANSFER_OUT","INTERNAL_TRANSFER_IN"))&&(search.isBlank()||it.title.contains(search,true)||it.category.contains(search,true))}
 LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(18.dp,12.dp,18.dp,96.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
  item{OutlinedTextField(search,{search=it},modifier=Modifier.fillMaxWidth(),label={Text(vm.t("بحث","Search"))},singleLine=true,leadingIcon={Icon(Icons.Default.Search,null)})}
  item{Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("ALL" to vm.t("الكل","All"),"INCOME" to vm.t("دخل","Income"),"EXPENSE" to vm.t("مصروف","Expense"),"TRANSFER" to vm.t("تحويل","Transfer"),"UNCLASSIFIED_IN" to vm.t("وارد غير مصنف","Unclassified in"),"UNCLASSIFIED_OUT" to vm.t("صادر غير مصنف","Unclassified out"),"BALANCE_ADJUSTMENT" to vm.t("تسوية رصيد","Adjustment")).forEach{(v,l)->FilterChip(selected=filter==v,onClick={filter=v},label={Text(l)})}}}
  if(entries.isEmpty())item{Empty(vm.t("لا حركات","No transactions"),vm.t("أضف حركة مالية من الزر أدناه.","Add a transaction using the button."))}
  item{Choice(listOf("DAY" to vm.t("حسب اليوم","By day"),"ACCOUNT" to vm.t("حسب الحساب","By account"),"CATEGORY" to vm.t("حسب التصنيف","By category")),grouping){grouping=it}}
  entries.groupBy{e->when(grouping){"ACCOUNT"->data.accounts.firstOrNull{it.id==e.accountId}?.name.orEmpty();"CATEGORY"->e.category.ifBlank{vm.t("بدون تصنيف","Uncategorized")};else->Planning.day(e).toString()}}.forEach{(label,rows)->item{Text(label,fontWeight=FontWeight.SemiBold,style=MaterialTheme.typography.labelLarge)};items(rows,key={it.id}){e->EntryRow(vm,e,preview);HorizontalDivider()}}
 }
}
@Composable private fun BudgetList(vm:MaliViewModel){
 LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(18.dp,12.dp,18.dp,96.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
  item{Text(vm.t("ميزانية الشهر الجاري","Current month"),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)}
  if(vm.snapshot.budgets.isEmpty())item{Empty(vm.t("لا ميزانيات","No budgets"),vm.t("ضع حدًا إجماليًا أو لكل تصنيف.","Set an overall or category spending limit."))}
  items(vm.snapshot.budgets,key={it.id}){b->
   val calculated=runCatching{Planning.budget(vm.snapshot,b,LocalDate.now())}.getOrNull();val used=Money(Currency.valueOf(b.currency),calculated?.spent?:vm.budgetSpent(b).minor);val limit=Money(Currency.valueOf(b.currency),calculated?.limit?:b.minor);val ratio=(used.minor.toDouble()/limit.minor.toDouble()).coerceIn(0.0,1.0).toFloat()
   Surface(shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surface){Column(Modifier.fillMaxWidth().padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
    Text(if(b.category=="*")vm.t("الميزانية الإجمالية","Overall budget")else b.category,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(vm.amount(used));Text(vm.amount(limit),color=MaterialTheme.colorScheme.onSurfaceVariant)}
    if(!vm.hidden)LinearProgressIndicator(progress={ratio},modifier=Modifier.fillMaxWidth(),color=if(used.minor>limit.minor)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
    Text(if(vm.hidden)"••••" else if(used.minor>limit.minor)vm.t("تم تجاوز الحد","Limit exceeded")else vm.t("المتبقي: ","Remaining: ")+runCatching{Money(limit.currency,Math.subtractExact(limit.minor,used.minor)).format()}.getOrDefault(vm.t("خارج النطاق","Out of range")),style=MaterialTheme.typography.bodySmall)
   }}
  }
  item{
   Surface(shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.primaryContainer){Column(Modifier.fillMaxWidth().padding(18.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
    Text(vm.t("ملخص الشهر","Monthly summary"),fontWeight=FontWeight.Bold)
    Currency.entries.filter{c->vm.snapshot.accounts.any{it.currency==c.name}}.forEach{c->
     val income=vm.monthlyTotal(Kind.INCOME,c);val expense=vm.monthlyTotal(Kind.EXPENSE,c)
     Text(if(vm.hidden)"••••" else vm.t("دخل ","Income ")+income.format()+vm.t("، إنفاق ",", spending ")+expense.format()+vm.t("، الصافي ",", net ")+(income+(-expense)).format())
    }
    if(vm.snapshot.accounts.isEmpty())Text(vm.t("أضف حسابًا للبدء.","Add an account to begin."))
   }}
  }
 }
}
@Composable private fun Choice(options:List<Pair<String,String>>,selected:String,onSelect:(String)->Unit){
 Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){options.forEach{(v,l)->FilterChip(selected=selected==v,onClick={onSelect(v)},label={Text(l)})}}
}
@Composable private fun AccountDialog(vm:MaliViewModel,close:()->Unit){
 var name by remember{mutableStateOf("")};var opening by remember{mutableStateOf("")};var currency by remember{mutableStateOf("ILS")};var type by remember{mutableStateOf("BANK")}
 var start by remember{mutableStateOf(LocalDate.now().toString())}
 val startDay=runCatching{LocalDate.parse(start)}.getOrNull()
 AlertDialog(onDismissRequest=close,title={Text(vm.t("حساب جديد","New account"))},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
  Text(vm.t("حسابات شائعة في فلسطين","Common accounts in Palestine"),style=MaterialTheme.typography.labelLarge)
  Choice(listOf("BOP" to vm.t("بنك فلسطين","Bank of Palestine"),"JAWAL" to vm.t("جوال باي","Jawwal Pay"),"PALPAY" to vm.t("بال باي","PalPay")),when(name){vm.t("بنك فلسطين","Bank of Palestine")->"BOP";vm.t("جوال باي","Jawwal Pay")->"JAWAL";vm.t("بال باي","PalPay")->"PALPAY";else->""}){p->
   name=when(p){"BOP"->vm.t("بنك فلسطين","Bank of Palestine");"JAWAL"->vm.t("جوال باي","Jawwal Pay");else->vm.t("بال باي","PalPay")}
   type=if(p=="BOP")"BANK" else "WALLET"
  }
  Text(vm.t("اختر اسم مرسل SMS الفعلي لاحقًا من إدارة الرسائل.","Choose the actual SMS sender later in Bank SMS."),style=MaterialTheme.typography.bodySmall)
  OutlinedTextField(name,{name=it.take(100)},label={Text(vm.t("اسم الحساب","Account name"))},singleLine=true,modifier=Modifier.testTag("accountName"))
  Text(vm.t("العملة","Currency"));Choice(Currency.entries.map{it.name to it.name},currency){currency=it}
  Text(vm.t("النوع","Type"));Choice(listOf("BANK","WALLET","CASH","DEBT").map{it to typeLabel(vm,it)},type){type=it}
  Text(vm.t("بداية سجل الحساب","Account start date"));Choice(listOf(LocalDate.now().toString() to vm.t("اليوم","Today"),LocalDate.now().withDayOfMonth(1).toString() to vm.t("بداية الشهر","Month start")).distinctBy{it.first},start){start=it}
  OutlinedTextField(start,{start=it.take(10)},label={Text("YYYY-MM-DD")},singleLine=true)
  OutlinedTextField(opening,{opening=it.take(40)},label={Text(vm.t("رصيد بداية التاريخ المحدد (سالب للدين)","Balance at start of selected date (negative for debt)"))},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true,modifier=Modifier.testTag("opening"))
 }},confirmButton={TextButton(onClick={vm.addAccount(name,Currency.valueOf(currency),type,opening,checkNotNull(startDay));close()},enabled=name.isNotBlank()&&startDay!=null&&startDay<=LocalDate.now()&&!vm.busy,modifier=Modifier.testTag("saveAccount")){Text(vm.t("حفظ","Save"))}},dismissButton={TextButton(onClick=close){Text(vm.t("إلغاء","Cancel"))}})
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun EntryDialog(vm:MaliViewModel,initialKind:String,close:()->Unit){
 val accounts=vm.snapshot.accounts;if(accounts.isEmpty()){LaunchedEffect(Unit){close()};return}
 val last=vm.snapshot.activeEntries.firstOrNull{it.source==null&&it.kind in setOf("EXPENSE","INCOME")&&accounts.any{a->a.id==it.accountId&&a.type!="DEBT"}}
 var accountId by remember{mutableStateOf(last?.accountId?:accounts.first().id)};val a=accounts.firstOrNull{it.id==accountId}?:return
 var kind by remember{mutableStateOf(initialKind)};var otherId by remember{mutableStateOf("")}
 var value by remember{mutableStateOf("")};var title by remember{mutableStateOf("")};var category by remember{mutableStateOf("")}
 var calc by remember{mutableStateOf(false)}
 val parsed=runCatching{QuickAmount.evaluate(value,Currency.valueOf(a.currency))}.getOrNull()
 ModalBottomSheet(onDismissRequest=close){Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=20.dp).padding(bottom=24.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
  Text(vm.t("إضافة حركة","Add transaction"),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
  if(last!=null)TextButton(onClick={accountId=last.accountId;kind=last.kind;value=java.math.BigDecimal.valueOf(last.minor,Currency.valueOf(last.currency).scale).toPlainString();title=last.title;category=last.category;otherId=""}){Text(vm.t("كرّر آخر حركة","Repeat last transaction"))}
  Choice(listOf("EXPENSE" to vm.t("مصروف","Expense"),"INCOME" to vm.t("دخل","Income"),"TRANSFER" to vm.t("تحويل","Transfer")),kind){kind=it;otherId=""}
  Text(vm.t("الحساب","Account"));Choice(accounts.map{it.id to it.name},accountId){accountId=it;otherId=""}
  if(kind=="TRANSFER"){Text(vm.t("إلى حساب بنفس العملة","To account in same currency"));Choice(accounts.filter{it.id!=a.id&&it.currency==a.currency}.map{it.id to it.name},otherId){otherId=it}}
  OutlinedTextField(value,{value=it.take(80)},label={Text(vm.t("المبلغ","Amount")+" "+a.currency)},keyboardOptions=KeyboardOptions(keyboardType=if(calc)KeyboardType.Text else KeyboardType.Decimal),singleLine=true,modifier=Modifier.fillMaxWidth().testTag("entryAmount"))
  TextButton(onClick={calc=!calc}){Text(vm.t("آلة حاسبة + − × ÷","Calculator + − × ÷"))}
  if(calc){listOf(listOf("7","8","9","+"),listOf("4","5","6","−"),listOf("1","2","3","×"),listOf("0",".","⌫","÷")).forEach{keys->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){keys.forEach{k->OutlinedButton(onClick={value=if(k=="⌫")value.dropLast(1)else (value+k).take(80)},modifier=Modifier.weight(1f)){Text(k)}}}};parsed?.let{Text("= "+vm.amount(it))}}
  OutlinedTextField(title,{title=it.take(150)},label={Text(vm.t("الوصف","Description"))},singleLine=true,modifier=Modifier.testTag("entryTitle"))
  LocalVoiceInput(vm){spoken->val n=VoiceDraft.parse(spoken,Currency.valueOf(a.currency));if(n!=null){value=n.first;title=n.second}else title=spoken.take(150)}
  if(kind!="TRANSFER"){
   val recent=vm.snapshot.activeEntries.filter{it.kind==kind&&it.category.isNotBlank()}.map{it.category}.distinct().take(6)
   Choice(recent.map{it to it},category){category=it;if(title.isBlank())title=it}
   OutlinedTextField(category,{category=it.take(100)},label={Text(vm.t("التصنيف","Category"))},singleLine=true)
  }
  Button(onClick={val m=checkNotNull(parsed);val description=title.ifBlank{category.ifBlank{vm.t(when(kind){"INCOME"->"دخل";"TRANSFER"->"تحويل";else->"مصروف"},when(kind){"INCOME"->"Income";"TRANSFER"->"Transfer";else->"Expense"})}};vm.addEntry(a,accounts.firstOrNull{it.id==otherId},Kind.valueOf(kind),java.math.BigDecimal.valueOf(m.minor,m.currency.scale).toPlainString(),description,if(kind=="TRANSFER")"" else category);close()},enabled=parsed?.minor?.let{it>0}==true&&(kind!="TRANSFER"||otherId.isNotBlank())&&!vm.busy&&!vm.hidden,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("saveEntry")){Text(vm.t("حفظ","Save"))}
  TextButton(onClick=close,modifier=Modifier.fillMaxWidth()){Text(vm.t("إلغاء","Cancel"))}
 }}
}
@Composable private fun BudgetDialog(vm:MaliViewModel,close:()->Unit){
 var category by remember{mutableStateOf("")};var value by remember{mutableStateOf("")};var currency by remember{mutableStateOf("ILS")}
 AlertDialog(onDismissRequest=close,title={Text(vm.t("ميزانية جديدة","New budget"))},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
  Text(vm.t("اترك التصنيف فارغًا للميزانية الإجمالية.","Leave category empty for an overall budget."));OutlinedTextField(category,{category=it.take(100)},label={Text(vm.t("التصنيف","Category"))},singleLine=true)
  Choice(Currency.entries.map{it.name to it.name},currency){currency=it}
  OutlinedTextField(value,{value=it.take(40)},label={Text(vm.t("الحد الشهري","Monthly limit"))},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
 }},confirmButton={TextButton(onClick={vm.addBudget(category.ifBlank{"*"},Currency.valueOf(currency),value);close()},enabled=value.isNotBlank()&&!vm.busy){Text(vm.t("حفظ","Save"))}},dismissButton={TextButton(onClick=close){Text(vm.t("إلغاء","Cancel"))}})
}
@Composable private fun SettingsLink(icon:ImageVector,title:String,subtitle:String,click:()->Unit,tag:String=""){
 Surface(onClick=click,modifier=Modifier.fillMaxWidth().heightIn(min=64.dp).then(if(tag.isNotEmpty())Modifier.testTag(tag) else Modifier),shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.surface){
  Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
   Surface(shape=RoundedCornerShape(12.dp),color=MaterialTheme.colorScheme.primaryContainer){Icon(icon,null,Modifier.padding(10.dp).size(22.dp))}
   Column(Modifier.weight(1f)){Text(title,fontWeight=FontWeight.SemiBold,style=MaterialTheme.typography.titleMedium);Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
  }
 }
}
@Composable private fun Settings(vm:MaliViewModel,lab:()->Unit,bank:()->Unit,ledger:()->Unit,security:()->Unit,planning:()->Unit,reports:()->Unit,receipts:()->Unit,budget:()->Unit,updates:()->Unit,documentActive:(Boolean)->Unit,people:()->Unit){
 var pass by remember{mutableStateOf("")};var action by remember{mutableStateOf("")}
 var reminderPending by remember{mutableIntStateOf(0)}
 val reminderPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){ok->if(ok)vm.updateBackupReminder(reminderPending)}
 val context=androidx.compose.ui.platform.LocalContext.current
 var settingsSection by rememberSaveable{mutableStateOf("TOOLS")}
 val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){uri->documentActive(false);if(uri!=null)vm.export(uri,pass);pass="";action=""}
 val import=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->documentActive(false);if(uri!=null)vm.import(uri,pass);pass="";action=""}
 Column(Modifier.fillMaxSize()){
  Row(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
   listOf("TOOLS" to vm.t("الأدوات","Tools"),"LOOK" to vm.t("المظهر","Appearance"),"DATA" to vm.t("البيانات","Data")).forEach{(k,l)->FilterChip(settingsSection==k,{settingsSection=k},{Text(l)},modifier=Modifier.weight(1f).heightIn(min=48.dp))}
  }
  key(settingsSection){Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
  if(settingsSection=="TOOLS"){
   SettingsLink(Icons.Default.SystemUpdate,vm.t("تحديثات التطبيق","App updates"),vm.t("الإصدار ","Version ")+BuildConfig.VERSION_NAME,updates,"onlineUpdates")
   SectionTitle(vm.t("إدارة أموالك","Manage your money"))
   SettingsLink(Icons.Default.PieChart,vm.t("الميزانيات","Budgets"),vm.t("حدود الإنفاق","Spending limits"),budget)
   SettingsLink(Icons.Default.Event,vm.t("التخطيط المالي","Financial planning"),vm.t("الأهداف والأقساط والتقويم","Goals, installments & calendar"),planning,"planning")
   SettingsLink(Icons.Default.BarChart,vm.t("التحليلات والتقارير","Analytics and reports"),vm.t("مقارنة وتصدير","Compare & export"),reports,"reports")
   SettingsLink(Icons.Default.ReceiptLong,vm.t("صور الفواتير","Receipts"),vm.t("مرفقات مشفرة","Encrypted attachments"),receipts)
   SectionTitle(vm.t("الرسائل والحماية","Messages & protection"))
   SettingsLink(Icons.Default.Message,vm.t("إدارة الرسائل والمراجعات","Bank messages and review"),vm.t("استيراد وربط المرسلين","Import & link senders"),bank,"bankSms")
   SettingsLink(Icons.Default.Calculate,vm.t("المحاسبة المتقدمة","Advanced ledger"),vm.t("تحويلات وقيود","Transfers & entries"),ledger)
  SettingsLink(Icons.Default.Person,vm.t("الأشخاص والديون","People & debts"),vm.t("التحويلات • ليّ وعليّ","Transfers • receivables & payables"),people)
   SettingsLink(Icons.Default.Shield,vm.t("الأمان والخصوصية","Security & privacy"),vm.t("القفل والتشفير","Lock & encryption"),security)
   SettingsLink(Icons.Default.Science,vm.t("مختبر الرسائل التجريبية","Synthetic SMS lab"),vm.t("بيانات تجريبية فقط","Synthetic data only"),lab)
  }
  if(settingsSection=="LOOK"){
  Text(vm.t("المظهر","Appearance"),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold)
  Choice(listOf("system" to vm.t("النظام","System"),"light" to vm.t("فاتح","Light"),"dark" to vm.t("داكن","Dark")),vm.theme){vm.changeTheme(it)}
  Choice(listOf("emerald" to vm.t("زمردي","Emerald"),"navy" to vm.t("كحلي","Navy"),"plum" to vm.t("بنفسجي","Plum"),"gold" to vm.t("ذهبي","Gold"),"ocean" to vm.t("فيروزي","Ocean"),"charcoal" to vm.t("فحمي","Charcoal")),vm.palette){vm.changePalette(it)}
  Choice(listOf("sans" to vm.t("خط النظام","System sans"),"serif" to vm.t("خط تقليدي","System serif"),"cairo" to "Cairo","noto" to "Noto Sans Arabic"),vm.fontStyle){vm.changeFont(it)}
  listOf(Triple("compact",vm.compact,vm.t("عرض مضغوط","Compact layout")),Triple("arabicDigits",vm.arabicDigits,vm.t("الأرقام العربية ١٢٣","Arabic digits ١٢٣")),Triple("currencyCode",vm.currencyCode,vm.t("رمز العملة ILS / USD","Currency codes")),Triple("accountCards",vm.accountCards,vm.t("بطاقات الحسابات","Account cards")),Triple("reduceMotion",vm.reduceMotion,vm.t("تقليل الحركة","Reduce motion")),Triple("haptics",vm.haptics,vm.t("اهتزاز عند التنقل","Navigation haptics"))).forEach{(k,v,l)->Row(verticalAlignment=Alignment.CenterVertically){Text(l,modifier=Modifier.weight(1f));Switch(v,{vm.appearance(k,it)})}}
  Text(vm.t("ترتيب الرئيسية","Home sections"),style=MaterialTheme.typography.titleMedium)
  vm.homeOrder.split(",").forEach{key->Row(verticalAlignment=Alignment.CenterVertically){Text(when(key){"balances"->vm.t("الأرصدة","Balances");"accounts"->vm.t("الحسابات","Accounts");"activity"->vm.t("الحركات","Activity");else->vm.t("الخصوصية","Privacy")},modifier=Modifier.weight(1f));IconButton(onClick={vm.moveHomeSection(key,-1)}){Icon(Icons.Default.KeyboardArrowUp,vm.t("أعلى","Up"))};IconButton(onClick={vm.moveHomeSection(key,1)}){Icon(Icons.Default.KeyboardArrowDown,vm.t("أسفل","Down"))}}}
  OutlinedButton(onClick={vm.setLanguage()},modifier=Modifier.fillMaxWidth()){Text(if(vm.arabic)"English" else "العربية")}
  }
  if(settingsSection=="DATA"){
  SectionTitle(vm.t("نسخ احتياطي","Backup"))
  Text(vm.t("ملف محلي مشفر بكلمة مرور. يمكن الدمج أو الاستبدال بعد المعاينة.","Local password-encrypted file. Merge or replace after preview."),style=MaterialTheme.typography.bodySmall)
  Button(onClick={action="export"},modifier=Modifier.fillMaxWidth(),enabled=!vm.busy){Text(vm.t("تصدير نسخة مشفرة","Export encrypted backup"))}
  OutlinedButton(onClick={action="import"},modifier=Modifier.fillMaxWidth(),enabled=!vm.busy){Text(vm.t("استعادة نسخة","Restore backup"))}
  Text(vm.t("تذكير النسخ الاحتياطي (التصدير يدوي فقط)","Backup reminder (manual export only)"),style=MaterialTheme.typography.titleSmall)
  Choice(listOf("0" to vm.t("إيقاف","Off"),"7" to vm.t("أسبوع","Weekly"),"14" to vm.t("أسبوعان","2 weeks"),"30" to vm.t("شهري","Monthly")),vm.backupReminderDays.toString()){v->val days=v.toInt();if(days>0&&android.os.Build.VERSION.SDK_INT>=33&&context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED){reminderPending=days;reminderPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)}else vm.updateBackupReminder(days)}
  Text(vm.t("اختر مجلدًا محليًا في منتقي الملفات؛ اختيار مزود سحابي قد يزامن الملف خارج مالي.","Choose a local folder in the system picker; cloud providers may sync the file outside Mali."),style=MaterialTheme.typography.bodySmall)
  HorizontalDivider();Text(vm.t("الخصوصية","Privacy"),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold)
  Text(vm.t("تبقى بياناتك المالية مشفرة محليًا. الإنترنت لتنزيل التحديثات فقط. قراءة الرسائل اختيارية.","Financial data remains encrypted locally. Internet is used only for downloading updates. SMS is opt-in."))
  OutlinedButton(onClick={vm.lock()},modifier=Modifier.fillMaxWidth()){Text(vm.t("قفل الخزنة الآن","Lock vault now"))}
  }
  Text("MALI "+BuildConfig.VERSION_NAME,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
  }}
 }
 if(action.isNotBlank())AlertDialog(onDismissRequest={action="";pass=""},title={Text(vm.t("كلمة مرور النسخة","Backup password"))},text={OutlinedTextField(pass,{pass=it.take(128)},label={Text(vm.t("6 أحرف على الأقل","At least 6 characters"))},visualTransformation=PasswordVisualTransformation(),singleLine=true)},confirmButton={TextButton(onClick={val selected=action;action="";documentActive(true);if(selected=="export")export.launch("Mali-backup.mali")else import.launch(arrayOf("application/octet-stream","*/*"))},enabled=pass.length>=6){Text(vm.t("متابعة","Continue"))}},dismissButton={TextButton(onClick={action="";pass=""}){Text(vm.t("إلغاء","Cancel"))}})
}
@Composable private fun SmsLab(vm:MaliViewModel){
 var sender by remember{mutableStateOf("DEMO")};var allowed by remember{mutableStateOf("DEMO")};var body by remember{mutableStateOf("تم خصم 45.50 شيكل لدى متجر تجريبي")}
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
  Surface(shape=RoundedCornerShape(18.dp),color=MaterialTheme.colorScheme.primaryContainer){Text(vm.t("مختبر معزول: استخدم رسائل اصطناعية فقط. لا يقرأ رسائل هاتفك ولا يغير رصيدك الحقيقي.","Isolated lab: use synthetic messages only. No phone SMS access or changes to real balances."),modifier=Modifier.padding(16.dp))}
  Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
   FilterChip(false,onClick={body="تم خصم 45.50 شيكل لدى متجر تجريبي";sender="DEMO"},label={Text("AR")})
   FilterChip(false,onClick={body="Received USD 500.00 from DEMO SHOP";sender="DEMO"},label={Text("EN")})
   FilterChip(false,onClick={body="חיוב JOD 1.234 ב DEMO SHOP";sender="DEMO"},label={Text("HE")})
   FilterChip(false,onClick={body="Your OTP is 321456";sender="DEMO"},label={Text("OTP")})
  }
  OutlinedTextField(allowed,{allowed=it.take(100)},label={Text(vm.t("المرسلون المسموحون (بفاصلة)","Allowed senders (comma separated)"))},modifier=Modifier.fillMaxWidth(),singleLine=true)
  OutlinedTextField(sender,{sender=it.take(50)},label={Text(vm.t("المرسل التجريبي","Demo sender"))},modifier=Modifier.fillMaxWidth(),singleLine=true)
  OutlinedTextField(body,{body=it.take(2000)},label={Text(vm.t("الرسالة الاصطناعية","Synthetic message"))},modifier=Modifier.fillMaxWidth().testTag("smsBody"),minLines=3)
  Button(onClick={vm.parseDemo(sender,allowed,body)},modifier=Modifier.fillMaxWidth().testTag("parseSms")){Text(vm.t("تحليل الرسالة","Analyze message"))}
  when(val r=vm.labResult){
   is ParseResult.Candidate->Surface(shape=RoundedCornerShape(18.dp),color=MaterialTheme.colorScheme.surface){Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
    Text(vm.t("حركة مقترحة للمراجعة","Candidate for review"),fontWeight=FontWeight.Bold);Text(vm.amount(r.money),style=MaterialTheme.typography.headlineMedium);Text(r.merchant);Text(if(r.income)vm.t("دخل","Income")else vm.t("مصروف","Expense"));Text(vm.t("الحساب: تجريبي معزول","Account: isolated demo"))
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Button(onClick={vm.confirmDemo()}){Text(vm.t("تأكيد","Confirm"))};OutlinedButton(onClick={vm.ignoreDemo()}){Text(vm.t("تجاهل وتعلّم","Ignore & learn"))}}
   }}
   is ParseResult.Review->{Text(vm.t("تحتاج مراجعة: ","Needs review: ")+r.reason,color=MaterialTheme.colorScheme.error);OutlinedButton(onClick={vm.ignoreDemo()}){Text(vm.t("تجاهل النمط","Ignore pattern"))}}
   ParseResult.Ignored->Text(vm.t("تم تجاهل الرسالة دون تسجيل حركة","Ignored without a transaction"))
   null->Unit
  }
  SectionTitle(vm.t("الحركات التجريبية","Demo activity"))
  vm.labHistory.forEach{r->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(r.merchant,modifier=Modifier.weight(1f));Text(vm.amount(r.money))}}
  SectionTitle(vm.t("قواعد التجاهل","Ignore rules"))
  vm.snapshot.rules.forEach{r->Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(r.label,modifier=Modifier.weight(1f));TextButton(onClick={vm.removeRule(r)}){Text(vm.t("إلغاء","Remove"))}}}
 }
}

@Composable private fun Onboarding(vm:MaliViewModel){
 var page by rememberSaveable{mutableIntStateOf(0)}
 val demo=remember(vm.arabic){
  val a=Account("demo-wallet",vm.t("محفظة تجريبية","Demo wallet"),"ILS","WALLET")
  val b=Account("demo-bank",vm.t("بنك تجريبي","Demo bank"),"ILS","BANK")
  val now=System.currentTimeMillis()
  Snapshot(accounts=listOf(a,b),entries=listOf(
   Entry("demo-open",a.id,null,"OPENING","ILS",20000,vm.t("افتتاحي","Opening"),"",now-5000),
   Entry("demo-income",b.id,null,"INCOME","ILS",70000,vm.t("دخل تجريبي","Demo income"),"",now-4000),
   Entry("demo-spend",a.id,null,"EXPENSE","ILS",2550,vm.t("مشتريات تجريبية","Demo purchase"),vm.t("تسوق","Shopping"),now-1000)))
 }
 Column(Modifier.fillMaxSize().safeDrawingPadding()){
  Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically){
   Column(Modifier.weight(1f)){Text(vm.t("تعرّف على مالي","Explore Mali"),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold);Text(vm.t("معاينة معزولة · بيانات وهمية","Isolated preview · fictional data"),style=MaterialTheme.typography.labelSmall)}
   TextButton(onClick=vm::finishOnboarding,modifier=Modifier.testTag("skipOnboarding")){Text(vm.t("تخطي","Skip"))}
  }
  Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf(vm.t("الرئيسية","Home"),vm.t("الحسابات","Accounts"),vm.t("الحركات","Activity")).forEachIndexed{i,label->FilterChip(page==i,{page=i},{Text(label)})}}
  Box(Modifier.weight(1f).fillMaxWidth()){
   when(page){
    0->Home(vm,{page=1},{page=2},{page=1},{page=2},demo)
    1->AccountList(vm,demo)
    else->ActivityList(vm,demo)
   }
  }
  Text(vm.t("يمكنك تصفح الشاشات والبحث والتصفية دون حفظ أي بيانات. عند البدء ستنشئ خزنة فارغة.","Browse real screens and filter without saving data. Getting started creates an empty vault."),modifier=Modifier.padding(horizontal=18.dp),style=MaterialTheme.typography.bodySmall)
  Button(onClick={if(page<2)page++ else vm.finishOnboarding()},modifier=Modifier.fillMaxWidth().padding(16.dp)){Text(if(page<2)vm.t("التالي","Next")else vm.t("إنشاء خزنـتي","Create my vault"))}
 }
}
