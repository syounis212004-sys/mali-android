package app.mali
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.mali.data.*
import app.mali.ledger.*
import app.mali.money.*
import kotlinx.coroutines.*
import java.util.Locale

@Composable fun StatementImportDialog(vm:MaliViewModel,documentActive:(Boolean)->Unit,close:()->Unit){
 val ctx=LocalContext.current;val scope=rememberCoroutineScope()
 var table by remember{mutableStateOf<List<List<String>>>(emptyList())}
 var account by remember{mutableStateOf(vm.snapshot.accounts.firstOrNull()?.id.orEmpty())}
 var delimiter by remember{mutableStateOf(",")}
 var mode by remember{mutableStateOf("CSV")}
 var sheetNumber by remember{mutableStateOf("1")}
 var confirmBalanceWarnings by remember{mutableStateOf(false)}
 var verifiedExtraction by remember{mutableStateOf(false)}
 var reviewPage by remember{mutableIntStateOf(0)}
 var lang by remember{mutableStateOf("ara")}
 var ocr by remember{mutableStateOf(false)}
 var draft by remember{mutableStateOf("")}
 var modelVersion by remember{mutableIntStateOf(0)}
 val xlsx=mode=="XLSX"
 val needsDraft=mode in setOf("PDF","IMAGE","TEXT","JSON")
 var format by remember{mutableStateOf(StatementDateFormat.ISO)}
 var error by remember{mutableStateOf(false)}
 var loading by remember{mutableStateOf(false)}
 var preview by remember{mutableStateOf<LocalStatementPlan?>(null)}
 var official by remember{mutableStateOf(false)}
 LaunchedEffect(preview){official=false;confirmBalanceWarnings=false;verifiedExtraction=false;reviewPage=0}
 var mapping by remember{mutableStateOf<Map<String,String>>(emptyMap())}
 val a=vm.snapshot.accounts.firstOrNull{it.id==account}
 val modelPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
  documentActive(false)
  if(uri!=null){loading=true;error=false;val selected=lang;scope.launch{try{withContext(Dispatchers.IO){LocalDocuments.install(ctx,uri,selected)};modelVersion++}catch(e:CancellationException){throw e}catch(_:Exception){error=true}finally{loading=false}}}
 }
 val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
  documentActive(false)
  if(uri!=null){loading=true;error=false;preview=null;table=emptyList()
   scope.launch{
    try{
     if(needsDraft){
      draft=withContext(Dispatchers.IO){when(mode){"PDF"->LocalDocuments.pdf(ctx,uri,ocr,lang);"IMAGE"->LocalDocuments.image(ctx,uri,lang);else->error("Paste text manually")}}
      require(draft.isNotBlank());return@launch
     }
     val result=withContext(Dispatchers.IO){checkNotNull(ctx.contentResolver.openInputStream(uri)).use{stream->if(xlsx)LocalXlsx.table(stream,checkNotNull(sheetNumber.toIntOrNull())-1)else stream.bufferedReader(Charsets.UTF_8).use{StatementCsv.table(it,delimiter.single())}}}
     require(result.size>=2)
     table=result
     val headers=result.first().map{it.trim().lowercase(Locale.ROOT)}
     val aliases=mapOf("date" to listOf("date","التاريخ"),"currency" to listOf("currency","العملة"),"signed" to listOf("amount","المبلغ"),"debit" to listOf("debit","مدين","خصم"),"credit" to listOf("credit","دائن","إيداع"),"reference" to listOf("reference","مرجع","رقم العملية"),"balance" to listOf("balance","الرصيد"),"description" to listOf("description","الوصف","البيان"))
     mapping=aliases.mapValues{(_,values)->headers.withIndex().filter{it.value in values}.singleOrNull()?.let{(it.index+1).toString()}.orEmpty()}
    }catch(e:CancellationException){throw e}catch(_:Exception){error=true}finally{loading=false}
   }
  }
 }
 AlertDialog(onDismissRequest={if(!loading)close()},title={Text(vm.t("استيراد كشف حساب","Import statement"))},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
  Text(vm.t("اختر الحساب ثم الملف المحلي. لا يتم رفع أي بيانات.","Select the account and local file. Nothing is uploaded."))
  Row(Modifier.horizontalScroll(rememberScrollState())){vm.snapshot.accounts.forEach{item->FilterChip(account==item.id,{account=item.id;preview=null},{Text(item.name+" "+item.currency)},enabled=!loading)}}
  Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("CSV" to "CSV","XLSX" to "Excel XLSX","PDF" to "PDF","IMAGE" to vm.t("صورة OCR","Image OCR"),"TEXT" to vm.t("لصق نص","Paste text"),"JSON" to vm.t("نتائج AI / JSON","AI results / JSON")).forEach{(v,label)->FilterChip(mode==v,{if(!loading){mode=v;table=emptyList();preview=null;draft=""}},{Text(label)},enabled=!loading)}}
  if(xlsx){Text(vm.t("اختر رقم الورقة من ملف Excel. قيم فقط دون معادلات.","Select an Excel worksheet number. Values only, no formulas."));OutlinedTextField(sheetNumber,{sheetNumber=it.filter(Char::isDigit).take(2);table=emptyList();preview=null},label={Text(vm.t("رقم الورقة (يبدأ من 1)","Worksheet number (starts at 1)"))},singleLine=true,enabled=!loading)}
  if(!xlsx&&mode!="JSON")Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("," to "CSV ,",";" to "CSV ;","\t" to "TSV").forEach{(v,l)->FilterChip(delimiter==v,{delimiter=v;table=emptyList();preview=null},{Text(l)},enabled=!loading)}}
  if(mode=="PDF")Row{Checkbox(ocr,{ocr=it},enabled=!loading);Text(vm.t("PDF مصور (OCR محلي)","Scanned PDF (offline OCR)"))}
  if(mode=="PDF"&&!ocr&&android.os.Build.VERSION.SDK_INT<35)Text(vm.t("استخراج PDF النصي يتطلب Android 15 فأحدث؛ فعّل OCR للإصدارات الأقدم.","Text extraction requires Android 15+; enable OCR on older versions."))
  if(mode=="IMAGE"||mode=="PDF"&&ocr){
   Row{listOf("ara" to vm.t("عربي","Arabic"),"eng" to vm.t("إنجليزي","English")).forEach{(v,l)->FilterChip(lang==v,{lang=v},{Text(l)},enabled=!loading)}}
   val ready=remember(lang,modelVersion){LocalDocuments.modelReady(ctx,lang)}
   Text(if(ready)vm.t("نموذج اللغة مثبت محليًا","Language model installed")else vm.t("ثبّت ملف traineddata الرسمي أولًا","Install the official traineddata first"))
   OutlinedButton(onClick={documentActive(true);modelPicker.launch(arrayOf("application/octet-stream","*/*"))},enabled=!loading){Text(vm.t("تثبيت نموذج اللغة من ملف","Install language model from file"))}
   TextButton(onClick={runCatching{ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("https://github.com/tesseract-ocr/tessdata_fast/raw/4.1.0/"+lang+".traineddata")))}.onFailure{error=true}},enabled=!loading){Text(vm.t("تنزيل نموذج اللغة الرسمي عبر المتصفح","Download official language model in browser"))}
  }
  if(mode !in setOf("TEXT","JSON"))OutlinedButton(onClick={documentActive(true);picker.launch(when(mode){"PDF"->arrayOf("application/pdf");"IMAGE"->arrayOf("image/*");"XLSX"->arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet","application/octet-stream");else->arrayOf("text/*","application/csv","application/vnd.ms-excel","application/octet-stream")})},enabled=!loading){Text(vm.t("اختر الملف","Choose file"))}
  if(needsDraft){
   if(mode=="JSON")Text(vm.t("الصق نتائج ChatGPT بصيغة MALI_STATEMENT_V1. راجع كل مبلغ مع الكشف الأصلي؛ لن تُنفذ اقتراحات الذكاء الاصطناعي تلقائيًا.","Paste ChatGPT results in MALI_STATEMENT_V1 format. Compare every amount with the original statement; AI suggestions never execute automatically."))else Text(vm.t("صحّح النص وحوّله إلى صفوف CSV أو TSV مع عناوين. لا تُسجل نتائج OCR مباشرة.","Correct the text into CSV/TSV rows with headers. OCR results never post directly."))
   OutlinedTextField(draft,{draft=it.take(180000);table=emptyList();preview=null},label={Text(vm.t("نص الكشف القابل للتصحيح","Editable statement text"))},modifier=Modifier.fillMaxWidth().heightIn(min=100.dp,max=230.dp),enabled=!loading)
   if(mode=="JSON")Text("""{"schema":"MALI_STATEMENT_V1","rows":[{"date":"2026-12-01","currency":"ILS","amount":"-12.50","description":"Example"}]}""",style=MaterialTheme.typography.bodySmall)
   OutlinedButton(enabled=draft.isNotBlank()&&!loading&&(mode!="JSON"||a!=null),onClick={
    loading=true;error=false;preview=null;val text=draft;val separator=delimiter.single();val structured=mode=="JSON";val selected=a
    scope.launch{try{table=withContext(Dispatchers.Default){if(structured)StructuredStatement.table(text,Currency.valueOf(checkNotNull(selected).currency))else StatementCsv.table(text.reader(),separator).also{require(it.size>=2)}};mapping=if(structured)StructuredStatement.mapping else emptyMap();if(structured)format=StatementDateFormat.ISO}catch(e:CancellationException){throw e}catch(_:Exception){error=true}finally{loading=false}}
   }){Text(vm.t("تحويل إلى جدول","Convert to table"))}
  }
  if(loading)LinearProgressIndicator(Modifier.fillMaxWidth())
  if(error)Text(vm.t("تعذر قراءة الكشف أو تعيين أعمدته. تحقق من الصيغة والتواريخ والمبالغ.","Could not read or map statement; check format, dates and amounts."),color=MaterialTheme.colorScheme.error)
  if(table.isNotEmpty()){
   Text(vm.t("أرقام الأعمدة من 1؛ اترك الحقول الاختيارية فارغة.","Column numbers start at 1; optional fields may be blank."))
   Text(table.first().mapIndexed{i,v->(i+1).toString()+": "+v.take(40)}.joinToString(" • "))
   val labels=listOf("date" to vm.t("التاريخ","Date"),"currency" to vm.t("العملة","Currency"),"signed" to vm.t("المبلغ الموقّع (+/-)","Signed amount (+/-)"),"debit" to vm.t("الخصم","Debit"),"credit" to vm.t("الإيداع","Credit"),"reference" to vm.t("المرجع","Reference"),"balance" to vm.t("الرصيد","Balance"),"description" to vm.t("الوصف","Description"))
   labels.chunked(2).forEach{pair->Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){pair.forEach{(k,l)->OutlinedTextField(mapping[k].orEmpty(),{mapping=mapping+(k to it.filter(Char::isDigit).take(2));preview=null},label={Text(l)},modifier=Modifier.weight(1f),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true)}}}
   Row(Modifier.horizontalScroll(rememberScrollState())){StatementDateFormat.entries.forEach{f->FilterChip(format==f,{format=f;preview=null},{Text(f.pattern)},enabled=!loading)}}
   Text(vm.t("إما عمود مبلغ موقّع أو عمودان خصم وإيداع. الصف الأول عناوين.","Use either signed amount or debit and credit columns. First row contains headers."))
   OutlinedButton(enabled=a!=null&&!loading,onClick={
    loading=true;error=false;preview=null
    val snapshot=vm.snapshot;val selected=checkNotNull(a);val captured=table;val selectedFormat=format;val selectedMapping=mapping
    scope.launch{try{
     preview=withContext(Dispatchers.Default){
      fun index(key:String)=selectedMapping[key]?.toIntOrNull()?.minus(1)
      val cols=StatementColumns(checkNotNull(index("date")),index("currency"),index("signed"),index("debit"),index("credit"),index("reference"),index("balance"),index("description"))
      LocalStatementImport.plan(snapshot,selected,StatementCsv.decode(captured,cols,Currency.valueOf(selected.currency),selectedFormat))
     }
    }catch(e:CancellationException){throw e}catch(_:Exception){error=true}finally{loading=false}}
   }){Text(vm.t("معاينة المطابقة","Preview matching"))}
  }
  preview?.let{p->
   Text(vm.t("حركات جديدة: ","New: ")+p.entries.size+" • "+vm.t("مطابقة: ","Matched: ")+p.results.count{it.status==StatementMatchStatus.LINK}+" • "+vm.t("تحتاج تحققًا: ","Review: ")+p.results.count{it.status==StatementMatchStatus.REVIEW})
   val pages=maxOf(1,(p.results.size+19)/20)
   val current=reviewPage.coerceIn(0,pages-1)
   p.results.drop(current*20).take(20).forEach{r->Text(r.row.date.toString()+" • "+vm.amount(r.row.movement)+" • "+when(r.status){StatementMatchStatus.ADD->vm.t("جديدة","New");StatementMatchStatus.LINK->vm.t("مطابقة","Matched");StatementMatchStatus.REVIEW->vm.t("تحتاج تحققًا","Review")});if(!vm.hidden&&r.row.description.isNotBlank())Text(r.row.description,style=MaterialTheme.typography.bodySmall)}
   if(pages>1)Row(horizontalArrangement=Arrangement.SpaceBetween,modifier=Modifier.fillMaxWidth()){TextButton(onClick={reviewPage--},enabled=current>0){Text(vm.t("السابق","Previous"))};Text((current+1).toString()+" / "+pages);TextButton(onClick={reviewPage++},enabled=current+1<pages){Text(vm.t("التالي","Next"))}}
   if(needsDraft){Row{Checkbox(verifiedExtraction,{verifiedExtraction=it});Text(vm.t("تحققت من المبالغ والتواريخ واتجاه الحركات في المصدر الأصلي","I verified amounts, dates and directions against the original source"))}}
   val check=p.balanceCheck
   if(check.checked>0)Text(vm.t("أزواج الأرصدة المفحوصة: ","Adjacent balances checked: ")+check.checked)
   if(check.inconsistent.isNotEmpty()||!check.orderKnown){
    Text(if(!check.orderKnown)vm.t("ترتيب الصفوف غير محسوم؛ لا يمكن التحقق من تسلسل الأرصدة.","Row order is unclear; balance continuity cannot be established.")else vm.t("اختلاف في تسلسل الأرصدة عند الصفوف: ","Balance sequence mismatch at rows: ")+check.inconsistent.take(12).joinToString(),color=MaterialTheme.colorScheme.error)
    Row{Checkbox(confirmBalanceWarnings,{confirmBalanceWarnings=it});Text(vm.t("راجعت التسلسل مع المصدر الأصلي","I checked the sequence against the original source"))}
   }
   if(p.corrections.isNotEmpty()){
    Text(vm.t("تصحيحات محتملة بمرجع مطابق: ","Possible exact-reference corrections: ")+p.corrections.size)
    p.corrections.take(10).forEach{c->val e=p.expected.entries.single{it.id==c.entryId};val currency=Currency.valueOf(e.currency);Text(vm.amount(Money(currency,c.oldMinor))+" → "+vm.amount(Money(currency,c.newMinor)))}
    Row{Checkbox(official,{official=it});Text(vm.t("أؤكد أن الكشف رسمي ونهائي وأن التصحيحات صحيحة. احتفظ بالأصل في سجل التعديل.","I confirm this is an official booked statement and the corrections are correct. Preserve originals in the audit history."))}
   }
   Text(vm.t("لا تُعدّل العمليات الملتبسة تلقائيًا، ولا تعالج التسويات السابقة دون مراجعة.","Ambiguous records and prior adjustments are not silently overwritten."))
  }
 }},confirmButton={TextButton(enabled=preview?.let{(it.entries.isNotEmpty()||official&&it.corrections.isNotEmpty())&&(confirmBalanceWarnings||it.balanceCheck.orderKnown&&it.balanceCheck.inconsistent.isEmpty())&&(!needsDraft||verifiedExtraction)}==true&&!loading&&!vm.busy&&!vm.hidden,onClick={val p=checkNotNull(preview);val corrections=if(official)p.corrections else emptyList();vm.advanced{it.applyStatement(p.expected,p.entries,corrections)};close()}){Text(vm.t("اعتماد الحركات المؤكدة","Apply confirmed movements"))}},dismissButton={TextButton(onClick=close,enabled=!loading){Text(vm.t("إغلاق","Close"))}})
}
