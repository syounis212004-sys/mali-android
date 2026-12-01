package app.mali
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import app.mali.data.*
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
@Composable fun ReceiptScreen(vm:MaliViewModel,documentActive:(Boolean)->Unit){
 var entry by remember{mutableStateOf("")};var view by remember{mutableStateOf<Receipt?>(null)}
 var search by remember{mutableStateOf("")}
 val pick=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->documentActive(false);if(uri!=null&&entry.isNotBlank())vm.addReceipt(entry,uri)}
 LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(18.dp,12.dp,18.dp,32.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
  item{Text(vm.t("فواتيرك المشفرة","Encrypted receipts"),style=MaterialTheme.typography.headlineSmall)
   Text(vm.t("الصور محفوظة داخل الخزنة بتشفير مستقل لكل صورة وتُضم للنسخة الاحتياطية. الحد الإجمالي الحالي 2.4 MB للصور المضغوطة.","Each image has independent encryption inside the vault and is included in backup. Current compressed-image total limit: 2.4 MB."),style=MaterialTheme.typography.bodySmall)
   OutlinedTextField(search,{search=it.take(100)},label={Text(vm.t("ابحث عن الحركة","Find transaction"))},modifier=Modifier.fillMaxWidth(),singleLine=true)
  }
  items(vm.snapshot.activeEntries.filter{it.title.contains(search,true)}.take(150),key={it.id}){e->
   Column(Modifier.fillMaxWidth().padding(8.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
    Text(e.title,style=MaterialTheme.typography.titleMedium)
    OutlinedButton(onClick={entry=e.id;documentActive(true);pick.launch(arrayOf("image/*"))},enabled=!vm.hidden&&!vm.busy){Text(vm.t("إرفاق صورة فاتورة","Attach receipt photo"))}
    vm.snapshot.receipts.filter{it.entryId==e.id}.forEach{r->Row(verticalAlignment=Alignment.CenterVertically){TextButton(onClick={view=r},enabled=!vm.hidden){Text(vm.t("عرض الفاتورة","View receipt"))};TextButton(onClick={vm.removeReceipt(r.id)},enabled=!vm.busy){Text(vm.t("حذف الصورة","Remove image"))}}}
   };HorizontalDivider()
  }
 }
 view?.takeIf{!vm.hidden}?.let{r->
  var bitmap by remember(r.id){mutableStateOf<android.graphics.Bitmap?>(null)}
  LaunchedEffect(r.id){
   bitmap=withContext(Dispatchers.IO){runCatching{val raw=ReceiptCrypto.open(r);try{BitmapFactory.decodeByteArray(raw,0,raw.size)}finally{raw.fill(0)}}.getOrNull()}
  }
  AlertDialog(onDismissRequest={view=null},title={Text(vm.t("الفاتورة","Receipt"))},text={bitmap?.let{Image(it.asImageBitmap(),contentDescription=vm.t("صورة الفاتورة","Receipt image"),modifier=Modifier.fillMaxWidth().heightIn(max=400.dp))}?:Text(vm.t("تحميل الصورة أو تعذر فكها","Loading or unable to decode"))},confirmButton={TextButton(onClick={view=null}){Text(vm.t("إغلاق","Close"))}})
 }
}
