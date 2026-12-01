package app.mali
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.mali.data.*
import app.mali.money.*
import java.time.LocalDate
import java.math.BigDecimal
@Composable private fun SelectPlan(options:List<Pair<String,String>>,selected:String,choose:(String)->Unit){
 Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){options.forEach{(id,label)->FilterChip(selected==id,{choose(id)},{Text(label)})}}
}
@Composable fun PlanningScreen(vm:MaliViewModel){
 val s=vm.snapshot
 var tab by remember{mutableStateOf("ALL")}
 var adding by remember{mutableStateOf(false)}
 var selected by remember{mutableStateOf<PlanItem?>(null)}
 var policy by remember{mutableStateOf<Budget?>(null)}
 var horizon by remember{mutableStateOf("30")}
 val today=LocalDate.now()
 val plans=s.plans.filter{tab=="ALL"||it.kind==tab||tab=="CALENDAR"&&it.kind!="GOAL"}
 LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(18.dp,12.dp,18.dp,36.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
  item{
   Surface(shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.primaryContainer){
    Column(Modifier.fillMaxWidth().padding(20.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
     Text(vm.t("خطّط لما هو قادم","Plan ahead"),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
     Text(vm.t("التزامات وأهداف ودخل متوقع — لا تتغير أرصدتك حتى تسجل حركة فعلية.","Goals, obligations and expected income — balances change only when posted."))
     Button(onClick={adding=true},enabled=s.accounts.isNotEmpty()&&!vm.hidden&&!vm.busy,modifier=Modifier.fillMaxWidth()){Text(vm.t("إضافة خطة مالية","Add financial plan"))}
    }
   }
  }
  item{
   Text(vm.t("الرصيد المتوقع","Projected balance"),style=MaterialTheme.typography.titleLarge)
   SelectPlan(listOf("7" to vm.t("أسبوع","7 days"),"30" to vm.t("شهر","30 days"),"90" to vm.t("3 أشهر","90 days")),horizon){horizon=it}
   s.accounts.forEach{a->
    val forecast=runCatching{Planning.forecast(s,a,today.plusDays(horizon.toLong()))}.getOrNull()
    Row(Modifier.fillMaxWidth().padding(vertical=5.dp),horizontalArrangement=Arrangement.SpaceBetween){Text(a.name);Text(forecast?.let(vm::amount)?:vm.t("خارج النطاق","Out of range"),fontWeight=FontWeight.SemiBold)}
    if(a.type!="DEBT")Text(vm.t("المتاح بعد حجز الادخار: ","Available after saving: ")+ (runCatching{vm.amount(Planning.available(s,a))}.getOrNull()?:vm.t("خارج النطاق","Out of range")),style=MaterialTheme.typography.labelMedium)
   }
  }
  item{HorizontalDivider();Text(vm.t("خطط وموعد الاستحقاق","Plans and due dates"),style=MaterialTheme.typography.titleLarge)
   SelectPlan(listOf("ALL" to vm.t("الكل","All"),"GOAL" to vm.t("الادخار","Savings"),"DEBT" to vm.t("الأقساط","Installments"),"INCOME" to vm.t("الدخل","Income"),"EXPENSE" to vm.t("الالتزامات","Bills"),"CALENDAR" to vm.t("التقويم","Calendar")),tab){tab=it}
   if(plans.isEmpty())Text(vm.t("لا توجد خطط بعد","No plans yet"),color=MaterialTheme.colorScheme.onSurfaceVariant)
  }
  items(plans.sortedBy{it.due},key={it.id}){p->
   val a=s.accounts.single{it.id==p.accountId};val c=Currency.valueOf(a.currency)
   val remaining=Planning.remaining(s,p);val complete=remaining==0L
   Surface(shape=RoundedCornerShape(18.dp),color=MaterialTheme.colorScheme.surface){Column(Modifier.fillMaxWidth().clickable{selected=p}.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
    Row(verticalAlignment=Alignment.CenterVertically){Text(p.title,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));Text(vm.amount(Money(c,p.minor)),fontWeight=FontWeight.SemiBold)}
    Text(a.name+" · "+p.due,style=MaterialTheme.typography.labelMedium)
    Text(if(vm.hidden)"••••" else if(complete)vm.t("مكتمل","Complete")else if(LocalDate.parse(p.due)<today)vm.t("متأخر","Overdue")else vm.t("متبقٍ ","Remaining ")+Money(c,remaining).format(),color=if(!vm.hidden&&!complete&&LocalDate.parse(p.due)<today)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
    if(!vm.hidden)LinearProgressIndicator(progress={(1.0-remaining.toDouble()/p.minor.toDouble()).toFloat().coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth())
   }}
  }
  item{HorizontalDivider();Text(vm.t("سياسات الميزانية","Budget policies"),style=MaterialTheme.typography.titleLarge)}
  items(s.budgets,key={it.id}){b->
   val state=runCatching{Planning.budget(s,b,today)}.getOrNull();val c=Currency.valueOf(b.currency)
   Surface(shape=RoundedCornerShape(18.dp),color=MaterialTheme.colorScheme.surface){Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
    Text(if(b.category=="*")vm.t("إجمالي","Overall")else b.category,fontWeight=FontWeight.Bold)
    if(state!=null){
     Text(state.period.start.toString()+" — "+state.period.endExclusive.minusDays(1))
     Text(vm.amount(Money(c,state.spent))+" / "+vm.amount(Money(c,state.limit)))
     if(!vm.hidden){LinearProgressIndicator(progress={(state.spent.toDouble()/state.limit.toDouble()).toFloat().coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth());if(java.math.BigInteger.valueOf(state.spent).multiply(java.math.BigInteger.valueOf(100))>=java.math.BigInteger.valueOf(state.limit).multiply(java.math.BigInteger.valueOf(state.warning.toLong())))Text(vm.t("بلغت حد التنبيه","Warning threshold reached"),color=MaterialTheme.colorScheme.error)}
    }else Text(vm.t("تعذر حساب الفترة","Could not calculate period"))
    OutlinedButton(onClick={policy=b},enabled=!vm.busy){Text(vm.t("بداية الشهر والترحيل والتنبيه","Period, rollover & warning"))}
   }}
  }
 }
 if(adding)PlanDialog(vm){adding=false}
 selected?.let{p->PlanProgressDialog(vm,p){selected=null}}
 policy?.let{b->BudgetPolicyDialog(vm,b){policy=null}}
}
@Composable private fun PlanDialog(vm:MaliViewModel,close:()->Unit){
 val s=vm.snapshot
 var title by remember{mutableStateOf("")};var kind by remember{mutableStateOf("GOAL")};var account by remember{mutableStateOf(s.accounts.firstOrNull{it.type!="DEBT"}?.id.orEmpty())};var other by remember{mutableStateOf("")}
 var amount by remember{mutableStateOf("")};var date by remember{mutableStateOf(LocalDate.now().toString())};var count by remember{mutableStateOf("1")};var category by remember{mutableStateOf("")}
 val a=s.accounts.firstOrNull{it.id==account};val b=s.accounts.firstOrNull{it.id==other}
 val valid=title.isNotBlank()&&a!=null&&runCatching{Money.parse(amount,Currency.valueOf(a.currency)).minor>0&&LocalDate.parse(date)!=null&&(kind=="GOAL"||count.toInt() in 1..120)&&(kind!="DEBT"||b!=null)}.getOrDefault(false)
 AlertDialog(onDismissRequest=close,title={Text(vm.t("خطة مالية جديدة","New financial plan"))},text={Column(Modifier.heightIn(max=430.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
  SelectPlan(listOf("GOAL" to vm.t("هدف ادخار","Savings goal"),"DEBT" to vm.t("دين وأقساط","Debt installments"),"INCOME" to vm.t("دخل متوقع","Expected income"),"EXPENSE" to vm.t("مصروف متكرر","Recurring expense")),kind){kind=it;other=""}
  OutlinedTextField(title,{title=it.take(150)},label={Text(vm.t("الاسم","Name"))},singleLine=true)
  Text(vm.t("الحساب","Account"));SelectPlan(s.accounts.filter{it.type!="DEBT"}.map{it.id to it.name+" "+it.currency},account){account=it;other=""}
  if(kind=="DEBT"){Text(vm.t("حساب الدين (رصيد سالب)","Debt account (negative balance)"));SelectPlan(s.accounts.filter{it.type=="DEBT"&&it.currency==a?.currency}.map{it.id to it.name},other){other=it};Text(vm.t("أضف حساب دين من الحسابات أولًا، والسداد تحويل لا مصروف.","Create a debt account first. Principal payments are transfers, not expenses."))}
  OutlinedTextField(amount,{amount=it.take(40)},label={Text(vm.t(if(kind=="DEBT")"إجمالي الدين" else "المبلغ",if(kind=="DEBT")"Total debt" else "Amount")+" "+a?.currency.orEmpty())},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
  OutlinedTextField(date,{date=it.take(10)},label={Text(vm.t("أول موعد YYYY-MM-DD","First due date YYYY-MM-DD"))},singleLine=true)
  if(kind!="GOAL")OutlinedTextField(count,{count=it.filter(Char::isDigit).take(3)},label={Text(vm.t("عدد المواعيد الشهرية","Number of monthly occurrences"))},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true)
  if(kind=="INCOME"||kind=="EXPENSE")OutlinedTextField(category,{category=it.take(100)},label={Text(vm.t("التصنيف أو المصدر","Category or source"))},singleLine=true)
 }},confirmButton={TextButton(onClick={val x=checkNotNull(a);vm.plan{it.schedule(title,kind,x,b,Money.parse(amount,Currency.valueOf(x.currency)),LocalDate.parse(date),category,if(kind=="GOAL")1 else count.toInt(),kind=="DEBT")};close()},enabled=valid&&!vm.busy&&!vm.hidden){Text(vm.t("حفظ","Save"))}},dismissButton={TextButton(onClick=close){Text(vm.t("إلغاء","Cancel"))}})
}
@Composable private fun PlanProgressDialog(vm:MaliViewModel,p:PlanItem,close:()->Unit){
 val s=vm.snapshot;val a=s.accounts.single{it.id==p.accountId};val c=Currency.valueOf(a.currency);val remaining=Planning.remaining(s,p)
 var value by remember{mutableStateOf(BigDecimal.valueOf(if(p.kind=="GOAL")p.allocated else remaining,c.scale).toPlainString())}
 val minor=runCatching{Money.parse(value,c).minor}.getOrNull()
 AlertDialog(onDismissRequest=close,title={Text(p.title)},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
  Text(vm.amount(Money(c,p.minor)))
  Text(vm.t("المتبقي: ","Remaining: ")+vm.amount(Money(c,remaining)))
  if(!vm.hidden){OutlinedTextField(value,{value=it.take(40)},label={Text(vm.t(if(p.kind=="GOAL")"إجمالي المبلغ المحجوز" else "مبلغ السداد الفعلي",if(p.kind=="GOAL")"Total reserved" else "Actual payment"))},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)}
  Text(if(p.kind=="GOAL")vm.t("الحجز لا يغير رصيد الحساب.","Reservation does not change account balance.")else vm.t("سيسجل التأكيد حركة فعلية بتاريخ اليوم. لا تؤكد دفعة مسجلة سابقًا.","Confirmation posts an actual transaction today. Do not confirm an already recorded payment."))
  if(s.planPayments.none{it.planId==p.id})TextButton(onClick={vm.plan{it.remove(p.id)};close()},enabled=!vm.busy){Text(vm.t("حذف الخطة","Remove plan"))}
 }},confirmButton={TextButton(onClick={val n=checkNotNull(minor);vm.plan{if(p.kind=="GOAL")it.allocate(p.id,n)else it.pay(p.id,n)};close()},enabled=!vm.hidden&&!vm.busy&&minor!=null&&(if(p.kind=="GOAL")minor in 0..p.minor else minor in 1..remaining)){Text(vm.t("تأكيد","Confirm"))}},dismissButton={TextButton(onClick=close){Text(vm.t("إغلاق","Close"))}})
}
@Composable private fun BudgetPolicyDialog(vm:MaliViewModel,b:Budget,close:()->Unit){
 val existing=vm.snapshot.budgetPolicies.firstOrNull{it.id==b.id}
 var day by remember{mutableStateOf((existing?.startDay?:1).toString())};var warning by remember{mutableStateOf((existing?.warning?:80).toString())};var carry by remember{mutableStateOf(existing?.rollover?:false)}
 AlertDialog(onDismissRequest=close,title={Text(vm.t("سياسة الميزانية","Budget policy"))},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
  OutlinedTextField(day,{day=it.filter(Char::isDigit).take(2)},label={Text(vm.t("بداية الشهر 1–31","Month start 1–31"))},singleLine=true)
  OutlinedTextField(warning,{warning=it.filter(Char::isDigit).take(3)},label={Text(vm.t("حد التنبيه %","Warning threshold %"))},singleLine=true)
  Row(verticalAlignment=Alignment.CenterVertically){Text(vm.t("ترحيل المتبقي للشهر القادم","Carry unused budget"),modifier=Modifier.weight(1f));Switch(carry,{carry=it})}
 }},confirmButton={TextButton(onClick={vm.plan{it.budgetPolicy(b.id,day.toInt(),carry,warning.toInt())};close()},enabled=day.toIntOrNull() in 1..31&&warning.toIntOrNull() in 1..100&&!vm.busy){Text(vm.t("حفظ","Save"))}},dismissButton={TextButton(onClick=close){Text(vm.t("إلغاء","Cancel"))}})
}
