package app.mali
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
@Composable fun SecurityScreen(vm:MaliViewModel){
 val activity=androidx.activity.compose.LocalActivity.current as? MainActivity
 var action by remember{mutableStateOf("")};var pin by remember{mutableStateOf("")};var confirm by remember{mutableStateOf("")}
 var trash by remember{mutableStateOf(vm.trashDays.toString())}
 var noticeKey by remember{mutableStateOf("")}
 val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){ok->if(ok&&noticeKey.isNotBlank())vm.setNotice(noticeKey,true);noticeKey=""}
 fun notice(key:String,value:Boolean){if(value&&Build.VERSION.SDK_INT>=33&&activity?.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED){noticeKey=key;permission.launch(Manifest.permission.POST_NOTIFICATIONS)}else vm.setNotice(key,value)}
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
  Text(vm.t("حماية الخزنة","Vault security"),style=MaterialTheme.typography.headlineSmall)
  Row(verticalAlignment=Alignment.CenterVertically){Text(vm.t("فتح بالبصمة","Biometric unlock"),modifier=Modifier.weight(1f));Switch(vm.biometricEnabled,{if(it)action="BIO"else activity?.disableBiometric()},enabled=!vm.busy&&activity!=null)}
  OutlinedButton(onClick={action="RECOVERY"},modifier=Modifier.fillMaxWidth(),enabled=!vm.busy){Text(if(vm.recoveryReady)vm.t("إنشاء مفتاح استرداد جديد","Rotate recovery key")else vm.t("إنشاء مفتاح استرداد","Create recovery key"))}
  Text(vm.t("القفل التلقائي بعد مغادرة التطبيق","Auto-lock after leaving"),style=MaterialTheme.typography.titleMedium)
  Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf(0 to vm.t("فوري","Now"),30 to "30 s",60 to "1 min",300 to "5 min").forEach{(v,l)->FilterChip(vm.lockDelaySeconds==v,{vm.setLockDelay(v)},{Text(l)})}}
  Row(verticalAlignment=Alignment.CenterVertically){Text(vm.t("السماح بلقطات الشاشة أثناء الفتح","Allow screenshots while unlocked"),modifier=Modifier.weight(1f));Switch(vm.screenshotsAllowed,{vm.setScreenshots(it)})}
  HorizontalDivider();Text(vm.t("خصوصية الإشعارات","Notification privacy"),style=MaterialTheme.typography.titleMedium)
  listOf(Triple("smsNotices",vm.smsNotices,vm.t("وصول رسالة مالية","New bank SMS")),Triple("reviewNotices",vm.reviewNotices,vm.t("مراجعات الرسائل","SMS reviews")),Triple("budgetNotices",vm.budgetNotices,vm.t("تنبيهات الميزانية عند فتح التطبيق","Budget alerts on unlock")),Triple("debtNotices",vm.debtNotices,vm.t("الأقساط عند فتح التطبيق","Installment alerts on unlock"))).forEach{(k,v,l)->Row(verticalAlignment=Alignment.CenterVertically){Text(l,modifier=Modifier.weight(1f));Switch(v,{notice(k,it)})}}
  Row(verticalAlignment=Alignment.CenterVertically){Text(vm.t("عرض إشعار عام على شاشة القفل دون تفاصيل","Generic notification on lock screen, no details"),modifier=Modifier.weight(1f));Switch(vm.publicNotices,{vm.setNotice("publicNotices",it)})}
  HorizontalDivider();Text(vm.t("سلة المحذوفات","Trash"),style=MaterialTheme.typography.titleMedium)
  OutlinedTextField(trash,{trash=it.filter(Char::isDigit).take(3)},label={Text(vm.t("مدة الاحتفاظ بالأيام","Retention in days"))},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
  TextButton(onClick={trash.toIntOrNull()?.let(vm::updateTrashDays)},enabled=trash.toIntOrNull() in 1..365&&!vm.busy){Text(vm.t("حفظ","Save"))}
  HorizontalDivider();OutlinedButton(onClick={action="RESTART"},modifier=Modifier.fillMaxWidth(),enabled=!vm.busy){Text(vm.t("ابدأ سجلًا ماليًا جديدًا","Start a new financial ledger"))}
  Text(vm.t("احتفظ بنسخة مشفرة من قسم المزيد قبل بدء سجل جديد إذا أردت. سيُمسح السجل والحسابات والمصادر، وتبقى الخزنة والبصمة والإعدادات.","Export an encrypted backup from More first if desired. Ledger, accounts and sources are cleared; vault, biometrics and settings stay."),style=MaterialTheme.typography.bodySmall)
  OutlinedButton(onClick={action="ERASE"},modifier=Modifier.fillMaxWidth(),enabled=!vm.busy,colors=ButtonDefaults.outlinedButtonColors(contentColor=MaterialTheme.colorScheme.error)){Text(vm.t("مسح جميع بيانات مالي","Erase all Mali data"))}
  Text(vm.t("المسح لا يحذف النسخ الاحتياطية التي صدّرتها خارج التطبيق.","Erasing does not delete backups exported outside Mali."),style=MaterialTheme.typography.bodySmall)
 }
 if(action.isNotBlank())AlertDialog(onDismissRequest={action="";pin="";confirm=""},title={Text(when(action){"BIO"->vm.t("تفعيل البصمة","Enable biometrics");"RECOVERY"->vm.t("مفتاح استرداد جديد","New recovery key");"RESTART"->vm.t("ابدأ من جديد","Start again");else->vm.t("مسح نهائي","Permanent erase")})},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
  if(action=="RECOVERY")Text(vm.t("المفتاح الجديد يبطل السابق. احفظه خارج الهاتف في مكان آمن.","The new key invalidates the old key. Save it in a safe place outside the device."))
  OutlinedTextField(pin,{pin=it.filter(Char::isDigit).take(12)},label={Text(vm.t("رمز الدخول الحالي","Current PIN"))},visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword))
  if(action in setOf("ERASE","RESTART")){Text(vm.t("اكتب DELETE لتأكيد مسح البيانات نهائيًا.","Type DELETE to confirm permanent data removal."));OutlinedTextField(confirm,{confirm=it.take(6)},singleLine=true)}
 }},confirmButton={TextButton(onClick={when(action){"BIO"->activity?.enrollBiometric(pin);"RECOVERY"->vm.generateRecovery(pin);"ERASE"->vm.eraseVault(pin);"RESTART"->vm.restartFinancialLedger(pin)};action="";pin="";confirm=""},enabled=pin.length>=6&&(action !in setOf("ERASE","RESTART")||confirm=="DELETE")&&!vm.busy){Text(vm.t("تأكيد","Confirm"))}},dismissButton={TextButton(onClick={action="";pin="";confirm=""}){Text(vm.t("إلغاء","Cancel"))}})
 vm.recoveryToken?.let{token->AlertDialog(onDismissRequest={},title={Text(vm.t("احفظ مفتاح الاسترداد الآن","Save your recovery key now"))},text={Column{Text(token,style=MaterialTheme.typography.titleMedium);Text(vm.t("سيختفي المفتاح عند الإغلاق. لا ترسله إلى أحد؛ لا يمكن استعادته من الخادم.","The key disappears when closed. Do not share it; there is no server to recover it."))}},confirmButton={TextButton(onClick=vm::dismissRecovery){Text(vm.t("حفظته في مكان آمن","I saved it securely"))}})}
}
