package app.mali
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.mali.data.*
import app.mali.money.*
import app.mali.ledger.Kind
import java.math.BigDecimal
import java.time.LocalDate
private fun Money.decimal()=BigDecimal.valueOf(minor,currency.scale).toPlainString()
@Composable private fun Pick(options:List<Pair<String,String>>,selected:String,choose:(String)->Unit){
 Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){options.forEach{(k,v)->FilterChip(selected==k,{choose(k)},{Text(v)})}}
}
@Composable fun LedgerScreen(vm:MaliViewModel,documentActive:(Boolean)->Unit={}){
 val s=vm.snapshot
 var action by remember{mutableStateOf("")}
 var selected by remember{mutableStateOf<Entry?>(null)}
 var categoryEdit by remember{mutableStateOf<FinanceCategory?>(null)}
 var search by remember{mutableStateOf("")}
 var account by remember{mutableStateOf("")}
 var currency by remember{mutableStateOf("")}
 var cat by remember{mutableStateOf("")}
 var from by remember{mutableStateOf("")};var to by remember{mutableStateOf("")}
 var trash by remember{mutableStateOf(false)}
 val filtered=s.entries.filter{e->
  (e.deletedAt!=null)==trash&&(account.isBlank()||e.accountId==account||e.otherId==account)&&(currency.isBlank()||e.currency==currency)&&(cat.isBlank()||e.category.contains(cat,true)||s.splits.any{it.entryId==e.id&&it.category.contains(cat,true)})&&
  (search.isBlank()||e.title.contains(search,true)||e.notes.contains(search,true))&&
  runCatching{val day=java.time.Instant.ofEpochMilli(e.date).atZone(java.time.ZoneId.systemDefault()).toLocalDate();(from.isBlank()||day>=LocalDate.parse(from))&&(to.isBlank()||day<=LocalDate.parse(to))}.getOrDefault(false)
 }
 LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(18.dp,12.dp,18.dp,32.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
  item{
   Text(vm.t("المحاسبة المتقدمة","Advanced ledger"),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
   if(s.accounts.isEmpty())Text(vm.t("أضف حسابًا من تبويب الحسابات أولًا.","Add an account from Accounts first."))
  }
  item{
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){Button(onClick={action="FX"},enabled=s.accounts.map{it.currency}.distinct().size>=2&&!vm.hidden&&!vm.busy,modifier=Modifier.weight(1f)){Text(vm.t("تحويل عملات","FX transfer"))};OutlinedButton(onClick={action="RATE"},enabled=!vm.hidden&&!vm.busy,modifier=Modifier.weight(1f)){Text(vm.t("سعر صرف","FX rate"))}}
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton(onClick={action="CATEGORY"},enabled=!vm.busy,modifier=Modifier.weight(1f)){Text(vm.t("تصنيف","Category"))};OutlinedButton(onClick={action="QUICK"},enabled=s.accounts.isNotEmpty()&&!vm.hidden&&!vm.busy,modifier=Modifier.weight(1f)){Text(vm.t("قالب سريع","Quick template"))}}
   OutlinedButton(onClick={action="STATEMENT"},enabled=!vm.hidden&&!vm.busy&&s.accounts.isNotEmpty(),modifier=Modifier.fillMaxWidth()){Text(vm.t("استيراد كشف حساب","Import statement"))}
   Button(onClick={action="CASH_EXCHANGE"},enabled=!vm.hidden&&!vm.busy&&s.accounts.any{a->a.type in setOf("BANK","WALLET")&&s.accounts.any{b->b.type=="CASH"&&b.currency==a.currency}},modifier=Modifier.fillMaxWidth()){Text(vm.t("سحب كاش بعمولة","Cash withdrawal with fee"))}
   if(!vm.hidden){
    val converted=runCatching{LedgerExtras.converted(s,Currency.ILS,LocalDate.now())}.getOrNull()
    Text(converted?.let{vm.t("الإجمالي بالشيكل: ","Total in ILS: ")+it.format()}?:vm.t("لا يوجد سعر صرف مؤرخ لكل العملات؛ الأرصدة مستقلة.","Missing dated exchange rates; balances stay separate."))
   }
  }
  item{Text(vm.t("أسعار الصرف اليدوية","Manual FX quotes"),style=MaterialTheme.typography.titleMedium)}
  items(s.rates.take(12),key={it.id}){r->Text(r.base+" → "+r.counter+" • "+(if(vm.hidden)"••••" else r.rate)+" • "+r.day)}
  item{Text(vm.t("التصنيفات","Categories"),style=MaterialTheme.typography.titleMedium)}
  items(s.categories,key={it.id}){c->Row(Modifier.fillMaxWidth().clickable{categoryEdit=c},verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(16.dp).background(runCatching{androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(c.color))}.getOrDefault(MaterialTheme.colorScheme.primary),androidx.compose.foundation.shape.CircleShape));Spacer(Modifier.width(8.dp));Text((s.categories.firstOrNull{it.id==c.parentId}?.name?.plus(" / ")?:"")+c.name,modifier=Modifier.weight(1f));Icon(Icons.Default.Edit,vm.t("تعديل اللون","Edit color"))}}
  item{Text(vm.t("القوالب","Templates"),style=MaterialTheme.typography.titleMedium)}
  items(s.quick,key={it.id}){q->Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(q.name);Text(vm.amount(Money(Currency.valueOf(s.accounts.single{it.id==q.accountId}.currency),q.minor)),style=MaterialTheme.typography.bodySmall)};TextButton(onClick={vm.advanced{it.useQuick(q)}},enabled=!vm.busy&&!vm.hidden){Text(vm.t("تسجيل","Post"))}}}
  item{HorizontalDivider();Text(vm.t("البحث والتعديلات","Search & edits"),style=MaterialTheme.typography.titleMedium)}
  item{OutlinedTextField(search,{search=it},label={Text(vm.t("الوصف أو الملاحظات","Description or notes"))},modifier=Modifier.fillMaxWidth(),singleLine=true)
   Pick(listOf("" to vm.t("كل الحسابات","All accounts"))+s.accounts.map{it.id to it.name},account){account=it}
   Pick(listOf("" to vm.t("كل العملات","All currencies"))+Currency.entries.map{it.name to it.name},currency){currency=it}
   OutlinedTextField(cat,{cat=it},label={Text(vm.t("التصنيف","Category"))},modifier=Modifier.fillMaxWidth(),singleLine=true)
   Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedTextField(from,{from=it.take(10)},label={Text(vm.t("من YYYY-MM-DD","From YYYY-MM-DD"))},modifier=Modifier.weight(1f),singleLine=true);OutlinedTextField(to,{to=it.take(10)},label={Text(vm.t("إلى YYYY-MM-DD","To YYYY-MM-DD"))},modifier=Modifier.weight(1f),singleLine=true)}
   Row(verticalAlignment=Alignment.CenterVertically){Text(vm.t("سلة المحذوفات","Trash"),modifier=Modifier.weight(1f));Switch(trash,{trash=it})}
  }
  items(filtered,key={it.id}){e->Row(Modifier.fillMaxWidth().clickable{selected=e;action="ENTRY"}.padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically){
   Column(Modifier.weight(1f)){Text(e.title,fontWeight=FontWeight.Medium);Text(e.kind+" • "+e.category,style=MaterialTheme.typography.labelSmall)}
   Text(vm.amount(Money(Currency.valueOf(e.currency),e.minor)));Icon(Icons.Default.ChevronRight,null)
  };HorizontalDivider()}
 }
 if(action=="CATEGORY"||action=="RATE"||action=="QUICK"||action=="FX")LedgerActionDialog(vm,action){action=""}
 categoryEdit?.let{c->var chosen by remember(c.id){mutableStateOf(c.color)};AlertDialog(onDismissRequest={categoryEdit=null},title={Text(c.name)},text={CategoryColors(chosen){chosen=it}},confirmButton={TextButton(onClick={vm.advanced{it.categoryColor(c.id,chosen)};categoryEdit=null}){Text(vm.t("حفظ","Save"))}},dismissButton={TextButton(onClick={categoryEdit=null}){Text(vm.t("إلغاء","Cancel"))}})}
 if(action=="STATEMENT"&&!vm.hidden)StatementImportDialog(vm,documentActive){action=""}
 if(action=="CASH_EXCHANGE")CashExchangeDialog(vm){action=""}
 if(action=="ENTRY")selected?.let{e->LedgerEntryDialog(vm,e){action="";selected=null}}
}
@Composable private fun CashExchangeDialog(vm:MaliViewModel,close:()->Unit){
 val s=vm.snapshot
 val sources=s.accounts.filter{a->a.type in setOf("BANK","WALLET")&&s.accounts.any{b->b.type=="CASH"&&b.currency==a.currency}}
 var aId by remember{mutableStateOf(sources.firstOrNull()?.id.orEmpty())}
 var bId by remember{mutableStateOf("")}
 var total by remember{mutableStateOf("")}
 var cash by remember{mutableStateOf("")}
 var existing by remember{mutableStateOf("")}
 val a=sources.firstOrNull{it.id==aId}
 val c=a?.let{Currency.valueOf(it.currency)}
 val targets=s.accounts.filter{it.type=="CASH"&&it.currency==a?.currency}
 val b=targets.firstOrNull{it.id==bId}
 val sent=c?.let{runCatching{Money.parse(total,it)}.getOrNull()}
 val received=c?.let{runCatching{Money.parse(cash,it)}.getOrNull()}
 val valid=sent!=null&&received!=null&&received.minor in 1..sent.minor&&b!=null
 val possible=s.activeEntries.filter{it.kind=="UNCLASSIFIED_OUT"&&it.accountId==aId&&it.currency==a?.currency&&it.minor==sent?.minor&&it.category.isBlank()&&it.source!=null}.take(30)
 val recent=possible.any{kotlin.math.abs(System.currentTimeMillis()-it.date)<=86400000L}
 AlertDialog(onDismissRequest=close,title={Text(vm.t("سحب كاش بعمولة","Cash withdrawal with fee"))},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
  Text(vm.t("من البنك أو المحفظة","From bank or wallet"));Pick(sources.map{it.id to it.name},aId){aId=it;bId="";existing=""}
  Text(vm.t("حساب الكاش","Cash account"));Pick(targets.map{it.id to it.name},bId){bId=it}
  OutlinedTextField(total,{total=it.take(40);existing=""},label={Text(vm.t("المبلغ المحوّل","Total debited"))},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
  OutlinedTextField(cash,{cash=it.take(40)},label={Text(vm.t("الكاش المستلم","Cash received"))},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
  if(sent!=null&&received!=null&&received.minor in 1..sent.minor)Text(vm.t("العمولة: ","Fee: ")+vm.amount(sent+(-received)),fontWeight=FontWeight.Bold)
  if(possible.isNotEmpty()){
   Text(vm.t("هل سجل التطبيق التحويل مسبقًا؟","Was the debit already recorded?"))
   Pick((if(recent)emptyList()else listOf("" to vm.t("حركة جديدة","New transaction")))+possible.map{e->e.id to (e.title+" · "+Planning.day(e))},existing){existing=it}
   if(recent&&existing.isBlank())Text(vm.t("اختر الحركة المطابقة لتجنب خصم المبلغ مرتين.","Select the matching debit to avoid double posting."))
  }
 }},confirmButton={TextButton(enabled=valid&&!vm.busy&&!vm.hidden&&(!recent||existing.isNotBlank())&&(existing.isBlank()||possible.any{it.id==existing}),onClick={
  vm.advanced{it.recordCashExchange(checkNotNull(a).id,checkNotNull(b).id,checkNotNull(sent),checkNotNull(received),existing.ifBlank{null})};close()
 }){Text(vm.t("حفظ","Save"))}},dismissButton={TextButton(onClick=close){Text(vm.t("إلغاء","Cancel"))}})
}
@Composable private fun LedgerActionDialog(vm:MaliViewModel,action:String,close:()->Unit){
 val s=vm.snapshot
 var name by remember{mutableStateOf("")};var value by remember{mutableStateOf("")};var received by remember{mutableStateOf("")};var fee by remember{mutableStateOf("")}
 var aId by remember{mutableStateOf(s.accounts.firstOrNull()?.id.orEmpty())};var bId by remember{mutableStateOf("")}
 var first by remember{mutableStateOf("USD")};var second by remember{mutableStateOf("ILS")};var date by remember{mutableStateOf(LocalDate.now().toString())}
 var parent by remember{mutableStateOf("")};var color by remember{mutableStateOf("")};var kind by remember{mutableStateOf("EXPENSE")};var cat by remember{mutableStateOf("")}
 val a=s.accounts.firstOrNull{it.id==aId};val b=s.accounts.firstOrNull{it.id==bId}
 val valid=when(action){"CATEGORY"->name.isNotBlank();"RATE"->first!=second&&value.isNotBlank();"QUICK"->a!=null&&name.isNotBlank()&&value.isNotBlank();else->a!=null&&b!=null&&a.currency!=b.currency&&value.isNotBlank()&&received.isNotBlank()}
 AlertDialog(onDismissRequest=close,title={Text(when(action){"CATEGORY"->vm.t("تصنيف جديد","New category");"RATE"->vm.t("سعر صرف مؤرخ","Dated exchange rate");"QUICK"->vm.t("قالب سريع","Quick template");else->vm.t("تحويل بين عملتين","Cross-currency transfer")})},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
  if(action=="CATEGORY"||action=="QUICK")OutlinedTextField(name,{name=it.take(100)},label={Text(vm.t("الاسم","Name"))},singleLine=true)
  if(action=="CATEGORY"){
   Pick(listOf("" to vm.t("رئيسي","Top level"))+s.categories.filter{it.parentId==null}.map{it.id to it.name},parent){parent=it}
   CategoryColors(color){color=it}
  }else if(action=="RATE"){
   Pick(Currency.entries.map{it.name to it.name},first){first=it};Pick(Currency.entries.map{it.name to it.name},second){second=it}
   OutlinedTextField(date,{date=it.take(10)},label={Text("YYYY-MM-DD")},singleLine=true)
   OutlinedTextField(value,{value=it.take(50)},label={Text("1 "+first+" = ? "+second)},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
  }else{
   Text(vm.t("من حساب","From account"));Pick(s.accounts.map{it.id to it.name+" "+it.currency},aId){aId=it;bId=""}
   if(action=="FX"){
    Text(vm.t("إلى حساب","To account"));Pick(s.accounts.filter{it.currency!=a?.currency}.map{it.id to it.name+" "+it.currency},bId){bId=it}
   }else{
    Pick(listOf("EXPENSE" to vm.t("مصروف","Expense"),"INCOME" to vm.t("دخل","Income")),kind){kind=it}
    OutlinedTextField(cat,{cat=it.take(100)},label={Text(vm.t("التصنيف","Category"))},singleLine=true)
   }
   OutlinedTextField(value,{value=it.take(40)},label={Text(vm.t("المبلغ ","Amount ")+a?.currency.orEmpty())},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
   if(action=="FX"){
    OutlinedTextField(received,{received=it.take(40)},label={Text(vm.t("المستلم ","Received ")+b?.currency.orEmpty())},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
    OutlinedTextField(fee,{fee=it.take(40)},label={Text(vm.t("العمولة الاختيارية ","Optional fee ")+a?.currency.orEmpty())},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
    Text(vm.t("التحويل لا يعد دخلًا أو مصروفًا؛ العمولة فقط مصروف.","Transfer is not income or expense; only the fee is an expense."))
   }
  }
 }},confirmButton={TextButton(onClick={
  vm.advanced{x->when(action){
   "CATEGORY"->x.category(name,parent.ifBlank{null},color)
   "RATE"->x.rate(Currency.valueOf(first),Currency.valueOf(second),date,value)
   "QUICK"->x.quick(name,checkNotNull(a),Kind.valueOf(kind),Money.parse(value,Currency.valueOf(a!!.currency)),cat)
   else->{val f=checkNotNull(a);val t=checkNotNull(b);val c=Currency.valueOf(f.currency);x.transfer(f,t,Money.parse(value,c),Money.parse(received,Currency.valueOf(t.currency)),fee.takeIf{it.isNotBlank()}?.let{Money.parse(it,c)},vm.t("تحويل عملات","FX transfer"))}
  }};close()
 },enabled=valid&&!vm.busy){Text(vm.t("حفظ","Save"))}},dismissButton={TextButton(onClick=close){Text(vm.t("إلغاء","Cancel"))}})
}
@Composable private fun LedgerEntryDialog(vm:MaliViewModel,e:Entry,close:()->Unit){
 val s=vm.snapshot;val c=Currency.valueOf(e.currency)
 val editable=LedgerExtras.canTrash(s,e)
 val changeAmount=LedgerExtras.canChangeAmount(s,e)
 var mode by remember{mutableStateOf("VIEW")};var title by remember{mutableStateOf(e.title)};var value by remember{mutableStateOf(Money(c,e.minor).decimal())};var cat by remember{mutableStateOf(e.category)};var notes by remember{mutableStateOf(e.notes)};var partCat by remember{mutableStateOf("")};var partValue by remember{mutableStateOf("")};var partCat2 by remember{mutableStateOf("")};var partValue2 by remember{mutableStateOf("")}
 AlertDialog(onDismissRequest=close,title={Text(e.title)},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
  Text(vm.amount(Money(c,e.minor)),style=MaterialTheme.typography.headlineSmall)
  if(vm.hidden){Text(vm.t("أظهر المبالغ قبل تعديل الحركة.","Show amounts before editing."));return@Column}
  when(mode){
   "EDIT"->{OutlinedTextField(title,{title=it.take(150)},label={Text(vm.t("الوصف","Title"))});OutlinedTextField(value,{value=it.take(40)},label={Text(vm.t("المبلغ","Amount"))},enabled=changeAmount);OutlinedTextField(cat,{cat=it.take(100)},label={Text(vm.t("التصنيف","Category"))});OutlinedTextField(notes,{notes=it.take(1000)},label={Text(vm.t("ملاحظات","Notes"))})}
   "CLASSIFY"->{Text(vm.t("سيبقى الرصيد دون تغيير","The balance will not change"));OutlinedTextField(cat,{cat=it.take(100)},label={Text(vm.t("التصنيف","Category"))})}
   "REFUND"->OutlinedTextField(value,{value=it.take(40)},label={Text(vm.t("مبلغ الاسترداد","Refund amount"))})
   "SPLIT"->{OutlinedTextField(partCat,{partCat=it.take(100)},label={Text(vm.t("التصنيف الأول","First category"))});OutlinedTextField(partValue,{partValue=it.take(40)},label={Text(vm.t("المبلغ الأول","First amount"))});OutlinedTextField(partCat2,{partCat2=it.take(100)},label={Text(vm.t("التصنيف الثاني","Second category"))});OutlinedTextField(partValue2,{partValue2=it.take(40)},label={Text(vm.t("المبلغ الثاني","Second amount"))})}
   "ERASE"->Text(vm.t("حذف نهائي للحركة وسجل تعديلاتها. لا يمكن التراجع.","Permanently delete this entry and its history. Cannot undo."))
   else->{
    if(e.deletedAt!=null){TextButton(onClick={vm.advanced{it.restore(e.id)};close()}){Text(vm.t("استعادة","Restore"))};TextButton(onClick={mode="ERASE"}){Text(vm.t("حذف نهائي","Delete forever"))}}
    else{
     TextButton(onClick={mode="EDIT"}){Text(vm.t("تعديل","Edit"))};if(editable){TextButton(onClick={vm.advanced{it.trash(e.id)};close()}){Text(vm.t("نقل إلى السلة","Move to trash"))}}
     if(e.kind in setOf("UNCLASSIFIED_IN","UNCLASSIFIED_OUT"))TextButton(onClick={mode="CLASSIFY"}){Text(vm.t("تصنيف كدخل أو مصروف","Classify as income or expense"))}
     if(e.kind=="EXPENSE"&&e.groupId==null&&s.splits.none{it.entryId==e.id})TextButton(onClick={mode="REFUND";value=""}){Text(vm.t("استرداد جزئي","Partial refund"))}
     if(e.kind=="EXPENSE"&&s.activeEntries.none{it.relatedId==e.id})TextButton(onClick={mode="SPLIT"}){Text(vm.t("تقسيم التصنيف","Split categories"))}
    }
    if(s.revisions.any{it.entryId==e.id})TextButton(onClick={vm.advanced{it.undo(e.id)};close()}){Text(vm.t("التراجع عن آخر تعديل","Undo latest change"))}
    s.revisions.filter{it.entryId==e.id}.take(10).forEach{r->Text(r.action+" • "+java.time.Instant.ofEpochMilli(r.date).toString(),style=MaterialTheme.typography.labelSmall)}
    if(!editable)Text(vm.t("يمكن تعديل الوصف والتصنيف، ولا تُحذف الحركة المرتبطة منفردة لحماية الترابط.","Linked entry metadata can be edited, but the entry cannot be deleted separately."))
   }
  }
 }},confirmButton={if(mode!="VIEW")TextButton(onClick={vm.advanced{x->when(mode){"EDIT"->x.edit(e.id,title,Money.parse(value,c).minor,cat,notes);"CLASSIFY"->x.classifyUnclassified(e.id,cat);"REFUND"->x.refund(e.id,Money.parse(value,c),vm.t("استرداد","Refund"));"SPLIT"->x.split(e.id,listOf(partCat to Money.parse(partValue,c).minor,partCat2 to Money.parse(partValue2,c).minor));"ERASE"->x.erase(e.id);else->Unit}};close()},enabled=!vm.busy&&!vm.hidden){Text(vm.t("تأكيد","Confirm"))}},dismissButton={TextButton(onClick=close){Text(vm.t("إغلاق","Close"))}})
}

@Composable private fun CategoryColors(selected:String,choose:(String)->Unit){
 Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
  listOf("","#176A50","#A54C3F","#244D75","#755B20","#69456E","#075D69").forEach{color->
   val value=if(color.isBlank())MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(color))
   FilterChip(selected==color,{choose(color)},{Box(Modifier.size(22.dp).background(value,androidx.compose.foundation.shape.CircleShape))})
  }
 }
}
