package app.mali
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.mali.money.*
import java.time.LocalDate
import java.math.BigInteger
@Composable private fun FilterOptions(options:List<Pair<String,String>>,selected:String,choose:(String)->Unit){
 Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){options.forEach{(v,l)->FilterChip(selected==v,{choose(v)},{Text(l)})}}
}
@Composable fun ReportScreen(vm:MaliViewModel,documentActive:(Boolean)->Unit){
 val ctx=androidx.compose.ui.platform.LocalContext.current
 var share by remember{mutableStateOf(false)}
 val today=LocalDate.now()
 var from by remember{mutableStateOf(today.withDayOfMonth(1).toString())};var to by remember{mutableStateOf(today.toString())}
 var previousFrom by remember{mutableStateOf("")};var previousTo by remember{mutableStateOf("")}
 var currency by remember{mutableStateOf("ILS")};var account by remember{mutableStateOf("")};var category by remember{mutableStateOf("")}
 var showDetails by remember{mutableStateOf(false)};var export by remember{mutableStateOf("")};var redact by remember{mutableStateOf(true)}
 var pending by remember{mutableStateOf<FinancialReport?>(null)}
 var report by remember{mutableStateOf<FinancialReport?>(null)}
 var loading by remember{mutableStateOf(true)}
 val reportSnapshot=vm.snapshot
 LaunchedEffect(reportSnapshot,from,to,currency,account,category,previousFrom,previousTo){
  loading=true;report=null
  kotlinx.coroutines.delay(180)
  val f=from;val t=to;val c=currency;val a=account;val cat=category;val pf=previousFrom;val pt=previousTo
  report=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default){runCatching{
   require(pf.isBlank()==pt.isBlank())
   Reports.build(reportSnapshot,ReportFilter(LocalDate.parse(f),LocalDate.parse(t),Currency.valueOf(c),a,cat),pf.takeIf{it.isNotBlank()}?.let(LocalDate::parse),pt.takeIf{it.isNotBlank()}?.let(LocalDate::parse))
  }.getOrNull()}
  loading=false
 }
 val csv=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")){uri->documentActive(false);val r=pending;pending=null;if(uri!=null&&r!=null)vm.exportReport(uri,r,"CSV",redact)}
 val pdf=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")){uri->documentActive(false);val r=pending;pending=null;if(uri!=null&&r!=null)vm.exportReport(uri,r,"PDF",redact)}
 val xlsx=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")){uri->documentActive(false);val r=pending;pending=null;if(uri!=null&&r!=null)vm.exportReport(uri,r,"XLSX",redact)}
 LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(18.dp,12.dp,18.dp,36.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
  item{Text(vm.t("صورتك المالية","Financial overview"),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
   FilterOptions(Currency.entries.map{it.name to it.name},currency){currency=it;account=""}
   FilterOptions(listOf("" to vm.t("كل الحسابات","All accounts"))+vm.snapshot.accounts.filter{it.currency==currency}.map{it.id to it.name},account){account=it}
   OutlinedTextField(category,{category=it.take(100)},label={Text(vm.t("التصنيف (فارغ للكل)","Category (blank for all)"))},modifier=Modifier.fillMaxWidth(),singleLine=true)
   Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedTextField(from,{from=it.take(10)},label={Text(vm.t("من","From"))},modifier=Modifier.weight(1f),singleLine=true);OutlinedTextField(to,{to=it.take(10)},label={Text(vm.t("إلى","To"))},modifier=Modifier.weight(1f),singleLine=true)}
   Text(vm.t("فترة مقارنة اختيارية YYYY-MM-DD","Optional comparison period YYYY-MM-DD"))
   Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedTextField(previousFrom,{previousFrom=it.take(10)},label={Text(vm.t("من","From"))},modifier=Modifier.weight(1f),singleLine=true);OutlinedTextField(previousTo,{previousTo=it.take(10)},label={Text(vm.t("إلى","To"))},modifier=Modifier.weight(1f),singleLine=true)}
  }
  if(loading)item{LinearProgressIndicator(Modifier.fillMaxWidth());Text(vm.t("حساب التقرير…","Calculating report…"))}else if(report==null)item{Text(vm.t("تحقق من تواريخ الفترتين","Check the date ranges"),color=MaterialTheme.colorScheme.error)}
  report?.let{r->
   item{Surface(shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.primaryContainer){Column(Modifier.fillMaxWidth().padding(20.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
    Text(vm.t("صافي الدخل والإنفاق المؤكد","Net confirmed income and spending"),style=MaterialTheme.typography.titleMedium)
    Text(if(vm.hidden)"••••••" else runCatching{(r.income+(-r.expense)).format()}.getOrDefault(vm.t("خارج النطاق","Out of range")),style=MaterialTheme.typography.headlineLarge,fontWeight=FontWeight.Bold)
    Text(vm.t("الدخل: ","Income: ")+vm.amount(r.income));Text(vm.t("المصروف الصافي: ","Net expense: ")+vm.amount(r.expense))
    listOf("UNCLASSIFIED_IN" to vm.t("وارد غير مصنف","Unclassified inflow"),"UNCLASSIFIED_OUT" to vm.t("صادر غير مصنف","Unclassified outflow"),"BALANCE_ADJUSTMENT" to vm.t("تسويات الرصيد","Balance adjustments")).forEach{(kind,label)->val sum=r.lines.filter{it.kind==kind}.fold(BigInteger.ZERO){v,e->v+BigInteger.valueOf(e.amount.minor)};if(sum.signum()!=0)Text(label+": "+if(sum.bitLength()<=63)vm.amount(Money(r.filter.currency,sum.toLong()))else "—")}
    Text(vm.t("الفترة المقارنة: ","Comparison: ")+vm.amount(r.previousExpense),style=MaterialTheme.typography.bodySmall)
    if(!vm.hidden){
     val max=listOf(r.income.minor,r.expense.minor,r.previousIncome.minor,r.previousExpense.minor,1L).max()
     listOf(vm.t("دخل حالي","Income") to r.income,vm.t("مصروف حالي","Expense") to r.expense,vm.t("دخل سابق","Previous income") to r.previousIncome,vm.t("مصروف سابق","Previous expense") to r.previousExpense).forEach{(label,m)->Text(label,style=MaterialTheme.typography.labelSmall);LinearProgressIndicator(progress={(m.minor.toDouble()/max.toDouble()).toFloat().coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth())}
    }
   }}}
   item{Text(vm.t("مؤشر الصحة المالية","Financial health"),style=MaterialTheme.typography.titleLarge)
    if(vm.hidden)Text("••••")else{
     Text(r.health?.let{"$it / 100"}?:vm.t("بيانات غير كافية","Insufficient data"),style=MaterialTheme.typography.headlineMedium)
     r.factors.forEach{(key,n)->Text(vm.t(when(key){"Savings rate"->"نسبة الادخار";"Current budget"->"الالتزام بالميزانية";"30-day liquidity"->"سيولة التزامات 30 يومًا";else->"الأقساط المستحقة"},key)+": $n/100")}
     Text(vm.t("متوسط متساوي للمؤشرات المتاحة فقط؛ ليس تقييمًا ائتمانيًا.","Equal average of available factors only; not a credit rating."),style=MaterialTheme.typography.bodySmall)
     Text(if(r.expense.minor>r.income.minor)vm.t("راجع أكبر التصنيفات وخفف الالتزامات غير الضرورية.","Review the largest categories and reduce optional commitments.")else vm.t("راقب الالتزامات القادمة وخصص جزءًا من الفائض للأهداف.","Monitor upcoming obligations and reserve part of the surplus for goals."))
    }
   }
   item{Text(vm.t("التصنيفات","Categories"),style=MaterialTheme.typography.titleLarge)
    if(!vm.hidden){
     val groups=r.lines.filter{it.kind=="EXPENSE"||it.kind=="REFUND"}.groupBy{it.category}.map{(c,rows)->c to rows.fold(BigInteger.ZERO){a,e->a+BigInteger.valueOf(e.amount.minor).let{if(e.kind=="REFUND")it.negate()else it}}}.sortedByDescending{it.second}
     groups.take(12).forEach{(c,n)->TextButton(onClick={category=c}){Text((c.ifBlank{vm.t("بدون تصنيف","Uncategorized")})+" · "+if(n.bitLength()<=63)Money(r.filter.currency,n.toLong()).format() else "—")}}
    }else Text("••••")
   }
   item{Text(vm.t("حركات غير معتادة","Unusual activity"),style=MaterialTheme.typography.titleLarge)
    if(!vm.hidden){Text(vm.t("مبالغ أكبر من ثلاثة أضعاف وسيط مصروفات المقارنة، عند وجود خمس حركات سابقة على الأقل.","Amounts above 3× comparison median, with at least five previous expenses."),style=MaterialTheme.typography.bodySmall);r.unusual.forEach{Text(it.title+" · "+it.amount.format())}}else Text("••••")
   }
   item{Row(verticalAlignment=Alignment.CenterVertically){Text(vm.t("تفاصيل الحركات","Transaction details"),modifier=Modifier.weight(1f));Switch(showDetails,{showDetails=it})}}
   if(showDetails)items(r.lines.take(100)){l->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(l.date+" · "+l.title,modifier=Modifier.weight(1f));Text(vm.amount(l.amount))}}
   item{Text(vm.t("تصدير تقرير يدويًا","Export report manually"),style=MaterialTheme.typography.titleMedium)
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){listOf("CSV","PDF","XLSX").forEach{type->OutlinedButton(onClick={export=type},enabled=!vm.hidden&&!vm.busy){Text(type)}}}
    OutlinedButton(onClick={share=true},enabled=!vm.hidden&&!vm.busy,modifier=Modifier.fillMaxWidth()){Text(vm.t("مشاركة ملخص دون أسماء مع ChatGPT أو تطبيق آخر","Share anonymous summary with ChatGPT or another app"))}
   }
  }
 }
 if(share&&!vm.hidden&&report!=null){
  val r=checkNotNull(report)
  val summary=AnalysisShare.text(r)
  AlertDialog(onDismissRequest={share=false},title={Text(vm.t("معاينة المعلومات التي ستشاركها","Preview shared information"))},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
   Text(vm.t("لن يرسل مالي أي بيانات تلقائيًا. الملخص لا يتضمن أسماء أو حسابات أو نصوص الرسائل، لكنه يتضمن أرقامك المالية.","Mali sends nothing automatically. The summary omits names, accounts and message text, but contains financial amounts."))
   Text(summary,style=MaterialTheme.typography.bodySmall)
  }},confirmButton={TextButton(onClick={share=false;ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT,summary),vm.t("مشاركة الملخص","Share summary")))}){Text(vm.t("مشاركة","Share"))}},dismissButton={TextButton(onClick={share=false}){Text(vm.t("إلغاء","Cancel"))}})
 }
 if(export.isNotBlank())AlertDialog(onDismissRequest={export=""},title={Text(vm.t("تصدير غير مشفر","Unencrypted export"))},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
  Text(vm.t("الملف غير مشفر. اختر مكانًا محليًا وآمنًا ولا تشاركه دون مراجعة.","This file is unencrypted. Choose a safe local location and review it before sharing."))
  Row(verticalAlignment=Alignment.CenterVertically){Checkbox(redact,{redact=it});Text(vm.t("إزالة أسماء الحسابات والأوصاف","Remove account names and descriptions"))}
 }},confirmButton={TextButton(onClick={pending=report;val type=export;export="";documentActive(true);when(type){"CSV"->csv.launch("Mali-report.csv");"PDF"->pdf.launch("Mali-report.pdf");else->xlsx.launch("Mali-report.xlsx")}},enabled=report!=null&&!loading&&!vm.hidden){Text(vm.t("تصدير","Export"))}},dismissButton={TextButton(onClick={export=""}){Text(vm.t("إلغاء","Cancel"))}})
}
