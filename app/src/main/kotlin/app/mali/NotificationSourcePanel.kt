package app.mali
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
@Composable fun NotificationSourcePanel(vm:MaliViewModel,permissionTick:Int){
 val ctx=LocalContext.current
 val granted=remember(permissionTick){ctx.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(ComponentName(ctx,BankNotificationListener::class.java))}
 var choosing by remember{mutableStateOf(false)}
 val sources=vm.snapshot.senders.filter{it.channel=="NOTIFICATION"}
 Card(Modifier.fillMaxWidth()){Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
  Text(vm.t("إشعارات البنوك","Bank notifications"),style=MaterialTheme.typography.titleMedium)
  Text(if(granted)vm.t("إذن النظام مفعّل؛ تحقق من أول إشعار مالي","System access granted; verify first financial notification")else vm.t("فعّل الوصول للإشعارات ثم اختر تطبيق البنك وحسابه.","Grant notification access, then choose your bank app and account."))
  val diag=ctx.getSharedPreferences("display",0)
  val dropped=remember(permissionTick,vm.snapshot.sms.size){diag.getInt("notificationCaptureFailures",0)+diag.getInt("smsCaptureFailures",0)}
  if(dropped>0)Text(vm.t("تنبيه: تعذر التقاط بعض الأحداث (","Capture failures (")+dropped+"). "+vm.t("تحقق من سجل البنك واستورد الرسائل الفائتة.","Check your bank and import missed SMS."),color=MaterialTheme.colorScheme.error)
  Text(vm.t("لا تُحفظ إشعارات التطبيقات غير المختارة. قد تحتاج السماح بالإعدادات المقيّدة من معلومات التطبيق.","Unselected app notifications are not stored. Sideloaded installs may require allowing restricted settings in App info."),style=MaterialTheme.typography.bodySmall)
  if(!granted){
   OutlinedButton(onClick={ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text(vm.t("فتح إذن الإشعارات","Open notification access"))}
   TextButton(onClick={ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+ctx.packageName)))}){Text(vm.t("معلومات التطبيق","App info"))}
  }
  sources.forEach{s->Text((s.packageName?:s.address)+" • "+(vm.snapshot.accounts.firstOrNull{it.id==s.accountId}?.name.orEmpty())+if(s.enabled)"" else vm.t(" • يحتاج إعادة اعتماد"," • Reapprove"));TextButton(onClick={vm.removeSender(s)},enabled=!vm.busy){Text(vm.t("إزالة الربط","Remove link"))}}
  Button(onClick={choosing=true},enabled=!vm.busy&&vm.snapshot.accounts.isNotEmpty(),modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text(vm.t("ربط تطبيق بنك أو محفظة","Link bank or wallet app"))}
  if(vm.snapshot.accounts.isEmpty())Text(vm.t("أنشئ حسابًا أولًا من تبويب الحسابات.","Create an account in Accounts first."))
 }}
 if(choosing){
  var apps by remember{mutableStateOf<List<BankNotificationSources.App>>(emptyList())}
  var search by remember{mutableStateOf("")};var pkg by remember{mutableStateOf("")}
  var account by remember{mutableStateOf("")};var suffix by remember{mutableStateOf("")}
  LaunchedEffect(Unit){apps=withContext(Dispatchers.IO){BankNotificationSources.apps(ctx)}}
  AlertDialog(onDismissRequest={choosing=false},title={Text(vm.t("اختر التطبيق والحساب","Choose app and account"))},text={
   LazyColumn(Modifier.heightIn(max=360.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
    item{OutlinedTextField(search,{search=it},label={Text(vm.t("بحث عن التطبيق","Search installed apps"))},singleLine=true)}
    items(apps.filter{it.label.contains(search,true)||it.pkg.contains(search,true)},key={it.pkg}){app->
     Row(Modifier.fillMaxWidth().clickable{pkg=app.pkg}.heightIn(min=48.dp)){RadioButton(pkg==app.pkg,onClick=null);Column{Text(app.label);Text(app.pkg,style=MaterialTheme.typography.bodySmall)}}
    }
    item{Text(vm.t("الحساب المرتبط","Linked account"))}
    items(vm.snapshot.accounts,key={it.id}){a->Row(Modifier.fillMaxWidth().clickable{account=a.id}.heightIn(min=48.dp)){RadioButton(account==a.id,onClick=null);Text(a.name+" • "+a.currency)}}
    item{OutlinedTextField(suffix,{suffix=it.filter{c->c in '0'..'9'}.take(4)},label={Text(vm.t("آخر 4 أرقام (اختياري)","Last 4 digits (optional)"))},singleLine=true)}
   }
  },confirmButton={TextButton(onClick={vm.approveNotificationSource(pkg,account,suffix);choosing=false},enabled=pkg.isNotBlank()&&account.isNotBlank()&&(suffix.isBlank()||suffix.length==4)&&!vm.busy){Text(vm.t("اعتماد المصدر والتسجيل الذكي","Approve source and smart posting"))}},dismissButton={TextButton(onClick={choosing=false}){Text(vm.t("إلغاء","Cancel"))}})
 }
}
