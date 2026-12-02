package app.mali

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable fun UpdateScreen(vm:MaliViewModel,documentActive:(Boolean)->Unit){
 val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->documentActive(false);if(uri!=null)vm.verifyUpdate(uri)}
 val active=vm.updateState in listOf("CHECKING","DOWNLOADING","VERIFYING")
 val release=vm.onlineRelease
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
  Surface(shape=RoundedCornerShape(26.dp),color=MaterialTheme.colorScheme.primaryContainer){
   Column(Modifier.fillMaxWidth().padding(20.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
    Icon(Icons.Default.SystemUpdate,null,Modifier.size(34.dp),tint=MaterialTheme.colorScheme.onPrimaryContainer)
    Text(vm.t("تحديثات مالي","Mali updates"),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
    Text(vm.t("الإصدار المثبت: ","Installed version: ")+BuildConfig.VERSION_NAME,style=MaterialTheme.typography.titleMedium)
    Text(vm.t("اتصال آمن للتحقق وتنزيل التطبيق فقط. لا تُرسل الرسائل أو الحسابات أو الأرصدة.","Secure connection only to check and download the app. SMS, accounts and balances are not sent."),style=MaterialTheme.typography.bodyMedium)
    Button(onClick=vm::checkOnlineUpdate,enabled=!active&&!vm.busy,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("checkUpdate")){
     Icon(Icons.Default.Refresh,null);Spacer(Modifier.width(8.dp));Text(vm.t("التحقق من تحديث","Check for update"))
    }
   }
  }
  when(vm.updateState){
   "CHECKING"->{LinearProgressIndicator(Modifier.fillMaxWidth());Text(vm.t("جارٍ التحقق من الإصدار المنشور…","Checking published version…"))}
   "CURRENT"->Text(vm.t("أنت على أحدث إصدار منشور.","You have the latest published version."),color=MaterialTheme.colorScheme.primary)
   "CHECK_FAILED"->Text(vm.t("تعذر التحقق. تحقق من الإنترنت أو توفر إصدار عام منشور، ثم حاول مجددًا.","Could not check. Check your connection and availability of a public release, then retry."),color=MaterialTheme.colorScheme.error)
   "DOWNLOADING"->{
    val size=release?.bytes?:1L
    LinearProgressIndicator(progress={(vm.updateBytes.toFloat()/size).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth())
    Text(String.format(Locale.ROOT,"%.1f / %.1f MiB",vm.updateBytes/1048576.0,size/1048576.0))
   }
   "VERIFYING"->{LinearProgressIndicator(Modifier.fillMaxWidth());Text(vm.t("التحقق من البصمة والتوقيع…","Verifying checksum and signing identity…"))}
   "DOWNLOAD_FAILED"->Text(vm.t("تعذر تنزيل الملف أو التحقق منه. لم يُثبّت أي تحديث. أعد المحاولة.","Download or verification failed. Nothing was installed. Retry."),color=MaterialTheme.colorScheme.error)
  }
  if(active)OutlinedButton(onClick=vm::cancelOnlineUpdate,modifier=Modifier.fillMaxWidth()){Text(vm.t("إلغاء العملية","Cancel operation"))}
  if(release!=null&&vm.updateState in listOf("AVAILABLE","DOWNLOAD_FAILED")){
   Surface(shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surface){
    Column(Modifier.fillMaxWidth().padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
     Text(vm.t("إصدار متاح","Update available"),style=MaterialTheme.typography.titleLarge)
     Text(release.version+" • "+String.format(Locale.ROOT,"%.1f MiB",release.bytes/1048576.0))
     Text(vm.t("قد يستغرق التنزيل وقتًا على الشبكات البطيئة. يُفضّل الاتصال المستقر.","Download may take time on slow networks. A stable connection is recommended."),style=MaterialTheme.typography.bodySmall)
     Button(onClick=vm::downloadOnlineUpdate,enabled=!vm.busy,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("downloadUpdate")){Icon(Icons.Default.Download,null);Spacer(Modifier.width(8.dp));Text(vm.t("تنزيل التحديث","Download update"))}
    }
   }
  }
  AnimatedVisibility(visible=vm.verifiedUpdate!=null,enter=if(vm.reduceMotion)EnterTransition.None else fadeIn(),exit=if(vm.reduceMotion)ExitTransition.None else fadeOut(),label="verified update"){
   Surface(shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surface){
    Column(Modifier.fillMaxWidth().padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
     Row(verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.Verified,null,tint=MaterialTheme.colorScheme.primary);Spacer(Modifier.width(8.dp));Text(vm.t("جاهز للتثبيت","Ready to install"),style=MaterialTheme.typography.titleLarge)}
     Text(vm.t("تطابقت هوية التطبيق وشهادة التوقيع ورقم الإصدار. خذ نسخة احتياطية مشفرة ثم أكّد التثبيت في نافذة أندرويد.","Package, signing identity and version match. Back up securely, then confirm in the Android installer."))
     Button(onClick=vm::installUpdate,enabled=vm.verifiedUpdate!=null,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("installUpdate")){Text(vm.t("تثبيت التحديث","Install update"))}
     OutlinedButton(onClick=vm::dismissUpdate,modifier=Modifier.fillMaxWidth()){Text(vm.t("حذف ملف التحديث","Discard update"))}
    }
   }
  }
  HorizontalDivider()
  Text(vm.t("تحديث من ملف محلي","Update from a local file"),style=MaterialTheme.typography.titleMedium)
  OutlinedButton(onClick={documentActive(true);picker.launch(arrayOf("application/vnd.android.package-archive","application/octet-stream"))},enabled=!active&&!vm.busy,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("localUpdate")){Text(vm.t("اختيار ملف APK","Choose APK file"))}
  Text(vm.t("لن يعمل تنزيل التحديث المباشر إذا أصبح مصدر الإصدارات خاصًا. لا يحتاج مالي إلى حساب أو رمز GitHub.","Online downloads require a public release source. Mali never needs a GitHub account or token."),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
 }
}
