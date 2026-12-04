package app.mali
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.mali.data.*
import app.mali.money.*

@Composable fun PeopleScreen(vm:MaliViewModel){
 val s=vm.snapshot
 val grouped=s.activeEntries.filter{it.personKey.isNotBlank()&&it.kind !in setOf("INTERNAL_TRANSFER_OUT","INTERNAL_TRANSFER_IN")}.groupBy{it.personKey}
 var selected by remember{mutableStateOf("")}
 var adding by remember{mutableStateOf(false)}
 var existingDebt by remember{mutableStateOf<Entry?>(null)}
 var assignment by remember{mutableStateOf<Entry?>(null)}
 val rows=grouped[selected].orEmpty()
 val label=rows.firstOrNull()?.personName.orEmpty()
 LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
  item{Text(vm.t("الأشخاص والديون","People & debts"),style=MaterialTheme.typography.headlineSmall)}
  item{
   s.accounts.map{it.currency}.distinct().forEach{code->
    val c=Currency.valueOf(code)
    val debts=s.accounts.filter{it.type=="DEBT"&&it.currency==code&&it.id.startsWith("person-debt:")}
    val r=debts.filter{it.id.endsWith(":R")}.fold(Money(c,0)){sum,a->sum+s.balance(a)}
    val p=debts.filter{it.id.endsWith(":P")}.fold(Money(c,0)){sum,a->sum+(-s.balance(a))}
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(vm.t("ليّ: ","Owed to me: ")+vm.amount(r));Text(vm.t("عليّ: ","I owe: ")+vm.amount(p))}
   }
   Button(onClick={adding=true;selected="";existingDebt=null},enabled=!vm.hidden&&!vm.busy&&s.accounts.any{it.type!="DEBT"}){Text(vm.t("سلفة أو سداد","Loan or repayment"))}
  }
  items(grouped.keys.sortedBy{grouped[it]?.firstOrNull()?.personName},key={it}){key->
   val entries=grouped.getValue(key)
   OutlinedButton(onClick={selected=key},modifier=Modifier.fillMaxWidth()){Text(entries.first().personName+" • "+entries.size)}
  }
  if(selected.isNotBlank())item{
   Text(label,style=MaterialTheme.typography.titleLarge)
   s.accounts.filter{it.id.startsWith("person-debt:"+selected+":")}.forEach{a->Text(vm.t(if(a.id.endsWith(":R"))"ليّ عنده: " else "عليّ له: ",if(a.id.endsWith(":R"))"Owed to me: " else "I owe: ")+vm.amount(if(a.id.endsWith(":R"))s.balance(a)else -s.balance(a)))}
   Button(onClick={adding=true;existingDebt=null},enabled=!vm.hidden&&!vm.busy){Text(vm.t("سلفة أو سداد","Loan or repayment"))}
   rows.take(200).forEach{e->
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(e.title+" • "+Planning.day(e));Text(vm.amount(Money(Currency.valueOf(e.currency),e.minor)))}
    if(e.kind in setOf("UNCLASSIFIED_IN","UNCLASSIFIED_OUT")){
     TextButton(onClick={assignment=e},enabled=!vm.hidden&&!vm.busy){Text(vm.t("تعديل الشخص أو فصل الاسم","Edit person or split name"))}
     TextButton(onClick={existingDebt=e;adding=true},enabled=!vm.hidden&&!vm.busy){Text(vm.t("ربط هذه الحركة بسلفة أو سداد","Link this movement to a loan or repayment"))}
    }
   }
  }
  item{Text(vm.t("تحويلات بلا شخص محدد","Transfers without a person"),style=MaterialTheme.typography.titleMedium)}
  items(s.activeEntries.filter{it.personKey.isBlank()&&it.kind in setOf("UNCLASSIFIED_OUT","UNCLASSIFIED_IN")}.take(100),key={it.id}){e->TextButton(onClick={assignment=e},enabled=!vm.hidden&&!vm.busy){Text(e.title+" • "+vm.amount(Money(Currency.valueOf(e.currency),e.minor)))}}
 }
 if(adding&&!vm.hidden)DebtDialog(vm,label,selected,existingDebt){adding=false;existingDebt=null}
 assignment?.takeIf{!vm.hidden}?.let{e->
  var name by remember(e.id){mutableStateOf(e.personName)}
  var separate by remember(e.id){mutableStateOf(false)}
  var merge by remember(e.id){mutableStateOf("")}
  AlertDialog(onDismissRequest={assignment=null},title={Text(vm.t("ربط الحركة بشخص","Assign person"))},text={Column{
   OutlinedTextField(name,{name=it.take(100);merge=""},label={Text(vm.t("الاسم","Name"))})
   Row{Checkbox(separate,{separate=it;merge=""});Text(vm.t("شخص مختلف رغم تطابق الاسم","Different person with same name"))}
   Text(vm.t("أو اختر شخصًا موجودًا","Or select an existing person"))
   Row(Modifier.horizontalScroll(rememberScrollState())){grouped.forEach{(key,entries)->FilterChip(merge==key,{merge=key;name=entries.first().personName;separate=false},{Text(entries.first().personName)})}}
  }},confirmButton={TextButton(onClick={vm.advanced{it.assignPerson(e.id,name,separate,merge.ifBlank{null})};assignment=null},enabled=!vm.busy){Text(vm.t("حفظ","Save"))}},dismissButton={TextButton(onClick={assignment=null}){Text(vm.t("إلغاء","Cancel"))}})
 }
}
@Composable private fun DebtDialog(vm:MaliViewModel,initial:String,key:String,original:Entry?,close:()->Unit){
 var name by remember{mutableStateOf(initial)}
 var account by remember{mutableStateOf(original?.accountId?:vm.snapshot.accounts.firstOrNull{it.type!="DEBT"}?.id.orEmpty())}
 var operation by remember{mutableStateOf(if(original?.kind=="UNCLASSIFIED_IN")"BORROW"else"LEND")}
 var value by remember{mutableStateOf(original?.let{java.math.BigDecimal.valueOf(it.minor,Currency.valueOf(it.currency).scale).toPlainString()}.orEmpty())}
 var existing by remember{mutableStateOf(original?.id.orEmpty())}
 val a=vm.snapshot.accounts.firstOrNull{it.id==account}
 val money=a?.let{runCatching{Money.parse(value,Currency.valueOf(it.currency))}.getOrNull()}
 val effectiveKey=key.ifBlank{PersonIdentity.key(name)}
 val possible=vm.snapshot.activeEntries.filter{it.kind==(if(operation in setOf("LEND","REPAY"))"UNCLASSIFIED_OUT"else"UNCLASSIFIED_IN")&&it.accountId==account&&it.currency==a?.currency&&it.minor==money?.minor&&(it.personKey.isBlank()||it.personKey==effectiveKey)}
 val recent=possible.any{kotlin.math.abs(System.currentTimeMillis()-it.date)<=86400000L}
 AlertDialog(onDismissRequest=close,title={Text(vm.t("سلفة أو سداد","Loan or repayment"))},text={Column(Modifier.verticalScroll(rememberScrollState())){
  OutlinedTextField(name,{name=it.take(100)},enabled=key.isBlank(),label={Text(vm.t("اسم الشخص","Person name"))})
  listOf("LEND" to vm.t("أعطيته سلفة","I lent"),"BORROW" to vm.t("أخذت منه سلفة","I borrowed"),"COLLECT" to vm.t("سدد لي","They repaid me"),"REPAY" to vm.t("سددت له","I repaid")).filter{(v,_)->original==null||if(original.kind=="UNCLASSIFIED_IN")v in setOf("BORROW","COLLECT")else v in setOf("LEND","REPAY")}.forEach{(v,l)->Row{RadioButton(operation==v,{operation=v;if(original==null)existing=""});TextButton(onClick={operation=v;if(original==null)existing=""}){Text(l)}}}
  Row(Modifier.horizontalScroll(rememberScrollState())){vm.snapshot.accounts.filter{it.type!="DEBT"}.forEach{acc->FilterChip(account==acc.id,{account=acc.id;existing=""},{Text(acc.name+" "+acc.currency)},enabled=original==null)}}
  OutlinedTextField(value,{value=it.take(40);existing=""},label={Text(vm.t("المبلغ","Amount"))},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),enabled=original==null)
  if(possible.isNotEmpty()){Text(vm.t("اربط الحركة الموجودة لتجنب الخصم مرتين","Link the existing movement to avoid duplicate posting"));possible.take(30).forEach{e->FilterChip(existing==e.id,{existing=e.id},{Text(e.title+" • "+Planning.day(e))})}}
 }},confirmButton={TextButton(enabled=name.isNotBlank()&&money?.minor?.let{it>0}==true&&!vm.busy&&(!recent||existing.isNotBlank())&&(existing.isBlank()||possible.any{it.id==existing}),onClick={vm.advanced{it.personDebt(name,effectiveKey,account,checkNotNull(money),operation,existing.ifBlank{null})};close()}){Text(vm.t("حفظ","Save"))}},dismissButton={TextButton(onClick=close){Text(vm.t("إلغاء","Cancel"))}})
}
