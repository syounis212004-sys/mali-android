package app.mali
import app.mali.data.*
import app.mali.ledger.*
import app.mali.money.*
import java.time.LocalDate
import java.math.BigInteger
import java.math.BigDecimal
import java.io.OutputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry
import android.graphics.*
import android.graphics.pdf.PdfDocument
data class ReportFilter(val from:LocalDate,val to:LocalDate,val currency:Currency,val account:String="",val category:String="")
data class ReportLine(val date:String,val account:String,val category:String,val title:String,val kind:String,val amount:Money)
data class FinancialReport(val filter:ReportFilter,val lines:List<ReportLine>,val income:Money,val expense:Money,val previousIncome:Money,val previousExpense:Money,val health:Int?,val factors:List<Pair<String,Int>>,val unusual:List<ReportLine>)
object Reports{
 private fun exact(v:BigInteger):Long{require(v.bitLength()<=63);return v.toLong()}
 private fun total(lines:List<ReportLine>,kind:String,c:Currency):Money=Money(c,exact(lines.filter{it.kind==kind||kind=="EXPENSE"&&it.kind=="REFUND"}.fold(BigInteger.ZERO){a,e->a+BigInteger.valueOf(e.amount.minor).let{if(e.kind=="REFUND")it.negate()else it}}))
 fun build(s:Snapshot,f:ReportFilter,compareFrom:LocalDate?=null,compareTo:LocalDate?=null):FinancialReport{
  require(f.from<=f.to&&f.from.plusYears(10)>=f.to)
  fun rows(start:LocalDate,end:LocalDate):List<ReportLine>{
   return s.activeEntries.filter{e->e.currency==f.currency.name&&(f.account.isBlank()||e.accountId==f.account||e.otherId==f.account)&&Planning.day(e)>=start&&Planning.day(e)<=end}
    .flatMap{e->
     val a=s.accounts.first{it.id==e.accountId}
     val splits=s.splits.filter{it.entryId==e.id}
     val parts=if(splits.isEmpty())listOf(e.category to e.minor)else splits.map{it.category to it.minor}
     parts.filter{f.category.isBlank()||it.first==f.category}.map{(cat,n)->ReportLine(Planning.day(e).toString(),a.name,cat,e.title,e.kind,Money(f.currency,n))}
    }.sortedBy{it.date}
  }
  val lines=rows(f.from,f.to)
  val days=java.time.temporal.ChronoUnit.DAYS.between(f.from,f.to)+1
  val prevStart=compareFrom?:f.from.minusDays(days);val prevEnd=compareTo?:f.from.minusDays(1)
  require(prevStart<=prevEnd&&prevStart.plusYears(10)>=prevEnd)
  val previous=rows(prevStart,prevEnd)
  val income=total(lines,"INCOME",f.currency);val expense=total(lines,"EXPENSE",f.currency)
  val prevIncome=total(previous,"INCOME",f.currency);val prevExpense=total(previous,"EXPENSE",f.currency)
  val savings=if(income.minor>0)BigInteger.valueOf(income.minor).subtract(BigInteger.valueOf(expense.minor)).multiply(BigInteger.valueOf(100)).divide(BigInteger.valueOf(income.minor)).coerceIn(BigInteger.ZERO,BigInteger.valueOf(100)).toInt()else null
  val relevant=s.budgets.filter{it.currency==f.currency.name&&it.category=="*"}
  val budgetScore=relevant.firstOrNull()?.let{b->runCatching{val st=Planning.budget(s,b,LocalDate.now());if(st.spent<=st.limit)100 else BigInteger.valueOf(st.limit).multiply(BigInteger.valueOf(100)).divide(BigInteger.valueOf(st.spent)).toInt()}.getOrNull()}
  val overdue=s.plans.filter{it.kind=="DEBT"&&s.accounts.any{a->a.id==it.accountId&&a.currency==f.currency.name}&&LocalDate.parse(it.due)<LocalDate.now()}
  val debtScore=if(overdue.isEmpty())null else overdue.count{Planning.remaining(s,it)==0L}*100/overdue.size
  val liquid=s.accounts.filter{it.currency==f.currency.name&&it.type!="DEBT"}.fold(BigInteger.ZERO){sum,a->sum+BigInteger.valueOf(s.balance(a).minor.coerceAtLeast(0))}
  val obligations=s.plans.filter{it.kind in listOf("EXPENSE","DEBT")&&s.accounts.any{a->a.id==it.accountId&&a.currency==f.currency.name}&&LocalDate.parse(it.due)<=LocalDate.now().plusDays(30)}.fold(BigInteger.ZERO){sum,p->sum+BigInteger.valueOf(Planning.remaining(s,p))}
  val liquidity=if(obligations.signum()>0)liquid.multiply(BigInteger.valueOf(100)).divide(obligations).coerceIn(BigInteger.ZERO,BigInteger.valueOf(100)).toInt()else null
  val factors=listOfNotNull(savings?.let{"Savings rate" to it},budgetScore?.let{"Current budget" to it},debtScore?.let{"Due installments" to it},liquidity?.let{"30-day liquidity" to it})
  val expenseRows=previous.filter{it.kind=="EXPENSE"&&it.amount.minor>0}.map{it.amount.minor}.sorted()
  val median=expenseRows.getOrNull(expenseRows.size/2)
  val unusual=if(expenseRows.size<5||median==null)emptyList()else lines.filter{it.kind=="EXPENSE"&&BigInteger.valueOf(it.amount.minor)>BigInteger.valueOf(median).multiply(BigInteger.valueOf(3))}.take(20)
  return FinancialReport(f,lines,income,expense,prevIncome,prevExpense,if(factors.isEmpty())null else factors.map{it.second}.average().toInt(),factors,unusual)
 }
 private fun rows(r:FinancialReport,redacted:Boolean):List<List<String>>{
  val header=listOf("Date","Account","Category","Description","Kind","Currency","Amount")
  val detail=r.lines.map{l->listOf(l.date,if(redacted)""else l.account,l.category,if(redacted)""else l.title,l.kind,l.amount.currency.name,BigDecimal.valueOf(l.amount.minor,l.amount.currency.scale).toPlainString())}
  return listOf(header)+detail
 }
 private fun csvCell(s:String):String{
  val safe=if(s.trimStart().firstOrNull() in listOf('=','+','-','@','\t','\r')&&s.toBigDecimalOrNull()==null)"'"+s else s
  return "\""+safe.replace("\"","\"\"")+"\""
 }
 fun csv(r:FinancialReport,redacted:Boolean,out:OutputStream){out.write("\uFEFF".toByteArray());rows(r,redacted).forEach{out.write((it.joinToString(","){c->csvCell(c)}+"\r\n").toByteArray(Charsets.UTF_8))}}
 private fun xml(s:String)=s.filter{it=='\n'||it=='\r'||it=='\t'||it.code>=32}.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;")
 fun xlsx(r:FinancialReport,redacted:Boolean,out:OutputStream){
  ZipOutputStream(out).use{z->
   fun add(path:String,content:String){z.putNextEntry(ZipEntry(path));z.write(content.toByteArray(Charsets.UTF_8));z.closeEntry()}
   add("[Content_Types].xml","""<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>""")
   add("_rels/.rels","""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
   add("xl/workbook.xml","""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Mali report" sheetId="1" r:id="rId1"/></sheets></workbook>""")
   add("xl/_rels/workbook.xml.rels","""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>""")
   val sheet=buildString{
    append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
    rows(r,redacted).forEachIndexed{i,row->append("<row r=\""+(i+1)+"\">");row.forEachIndexed{j,v->
     val ref=('A'+j).toString()+(i+1)
     // Inline strings preserve exact decimal amounts even beyond Excel's 15-digit limit.
     append("<c r=\"$ref\" t=\"inlineStr\"><is><t xml:space=\"preserve\">"+xml(v)+"</t></is></c>")
    };append("</row>")}
    append("</sheetData></worksheet>")
   }
   add("xl/worksheets/sheet1.xml",sheet)
  }
 }
 fun pdf(r:FinancialReport,redacted:Boolean,out:OutputStream){
  val doc=PdfDocument();val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.rgb(32,49,40);textSize=11f}
  try{
   val lines=rows(r,redacted).drop(1)
   val pages=lines.chunked(32).ifEmpty{listOf(emptyList())}
   pages.forEachIndexed{i,page->
    val p=doc.startPage(PdfDocument.PageInfo.Builder(595,842,i+1).create());val cv=p.canvas
    paint.textSize=23f;cv.drawText("MALI | Financial report",40f,50f,paint)
    paint.textSize=11f;cv.drawText(r.filter.from.toString()+" — "+r.filter.to+"  |  "+r.filter.currency.name,40f,75f,paint)
    cv.drawText("Income: "+r.income.format()+"  Expense: "+r.expense.format(),40f,96f,paint)
    var y=128f
    page.forEach{row->
     cv.drawText(row[0]+"  "+row[4]+"  "+row[6]+" "+row[5],40f,y,paint)
     val details=listOf(row[1],row[2],row[3]).filter{it.isNotBlank()}.joinToString(" · ")
     if(details.isNotBlank())cv.drawText(details.take(75),40f,y+12f,paint)
     y+=21f
    }
    cv.drawText("Page "+(i+1)+" / "+pages.size,40f,820f,paint);doc.finishPage(p)
   }
   doc.writeTo(out)
  }finally{doc.close()}
 }
}
