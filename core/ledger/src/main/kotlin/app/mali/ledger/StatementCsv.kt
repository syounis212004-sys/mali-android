package app.mali.ledger

import app.mali.money.Currency
import app.mali.money.Money
import java.io.Reader
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

/** Column mapping is explicit; a bank-specific layout must be confirmed before decoding. */
data class StatementColumns(
 val date:Int,val currency:Int?=null,val signedAmount:Int?=null,
 val debit:Int?=null,val credit:Int?=null,val reference:Int?=null,
 val balance:Int?=null,val description:Int?=null
){
 init{
  require((signedAmount!=null&&debit==null&&credit==null)||(signedAmount==null&&debit!=null&&credit!=null))
  val indices=listOfNotNull(date,currency,signedAmount,debit,credit,reference,balance,description)
  require(indices.all{it in 0..63}&&indices.distinct().size==indices.size)
 }
}
enum class StatementDateFormat(val pattern:String){ISO("uuuu-MM-dd"),DAY_MONTH_YEAR("dd/MM/uuuu"),MONTH_DAY_YEAR("MM/dd/uuuu"),EXCEL_SERIAL("Excel serial")}
data class StatementRow(val rowNumber:Int,val date:LocalDate,val movement:Money,val reference:String?,val balance:Money?,val description:String)

object StatementCsv{
 private const val MAX_CHARS=8*1024*1024
 private const val MAX_ROWS=50001
 private const val MAX_COLUMNS=64
 private const val MAX_CELL=4096
 /** Bounded CSV syntax parser. Quoted delimiters, newlines and escaped quotes are preserved. */
 fun table(reader:Reader,delimiter:Char=','):List<List<String>>{
  require(delimiter==','||delimiter==';'||delimiter=='\t')
  val rows=mutableListOf<List<String>>()
  var row=mutableListOf<String>()
  val cell=StringBuilder()
  var quoted=false;var closed=false;var skipLf=false;var count=0
  fun finishCell(){
   require(row.size<MAX_COLUMNS)
   row.add(cell.toString());cell.setLength(0);closed=false
  }
  fun finishRow(){
   finishCell()
   if(row.any{it.isNotBlank()}){require(rows.size<MAX_ROWS);rows.add(row.toList())}
   row=mutableListOf()
  }
  fun append(ch:Char){require(cell.length<MAX_CELL);cell.append(ch)}
  while(true){
   val code=reader.read();if(code<0)break
   require(++count<=MAX_CHARS)
   val ch=code.toChar()
   if(count==1&&ch=='\uFEFF')continue
   if(skipLf){skipLf=false;if(ch=='\n')continue}
   if(quoted){
    if(ch=='"'){quoted=false;closed=true}else append(ch)
    continue
   }
   if(closed){
    when(ch){
     '"'->{append('"');quoted=true;closed=false}
     delimiter->finishCell()
     '\r','\n'->{finishRow();skipLf=ch=='\r'}
     else->error("Unexpected character after quoted cell")
    }
    continue
   }
   when(ch){
    '"'->{require(cell.isEmpty());quoted=true}
    delimiter->finishCell()
    '\r','\n'->{finishRow();skipLf=ch=='\r'}
    else->append(ch)
   }
  }
  require(!quoted){"Unterminated quoted cell"}
  if(row.isNotEmpty()||cell.isNotEmpty()||closed)finishRow()
  return rows
 }
 fun decode(table:List<List<String>>,columns:StatementColumns,accountCurrency:Currency,format:StatementDateFormat=StatementDateFormat.ISO,headerRows:Int=1,excludedRows:Set<Int> = emptySet()):List<StatementRow>{
  require(table.size<=MAX_ROWS&&headerRows in 0..table.size&&excludedRows.all{it in 1..table.size})
  val fmt=if(format==StatementDateFormat.EXCEL_SERIAL)null else DateTimeFormatter.ofPattern(format.pattern,Locale.ROOT).withResolverStyle(ResolverStyle.STRICT)
  return table.mapIndexedNotNull{index,row->
   val rowNumber=index+1
   if(index<headerRows||rowNumber in excludedRows)return@mapIndexedNotNull null
   require(row.size<=MAX_COLUMNS&&row.all{it.length<=MAX_CELL})
   fun get(column:Int?):String=if(column==null)"" else row.getOrNull(column)?.trim()?:error("Missing column at row "+rowNumber)
   val code=get(columns.currency)
   val currency=if(code.isEmpty())accountCurrency else Currency.valueOf(code.uppercase(Locale.ROOT))
   require(currency==accountCurrency){"Different account currency at row "+rowNumber}
   fun amount(column:Int?):Money=get(column).let{if(it.isBlank())Money(currency,0) else Money.parse(it,currency)}
   val movement=if(columns.signedAmount!=null)amount(columns.signedAmount) else {
    val debit=amount(columns.debit);val credit=amount(columns.credit)
    require(debit.minor>=0&&credit.minor>=0&&(debit.minor==0L||credit.minor==0L)){"Ambiguous debit/credit at row "+rowNumber}
    credit+(-debit)
   }
   require(movement.minor!=0L&&movement.minor!=Long.MIN_VALUE){"Missing or invalid movement at row "+rowNumber}
   val reference=get(columns.reference).ifBlank{null}
   require(reference==null||reference.length<=150)
   val balance=get(columns.balance).ifBlank{null}?.let{Money.parse(it,currency)}
   val date=if(fmt==null){val serial=java.math.BigDecimal(get(columns.date)).intValueExact();require(serial in 61..2958465);LocalDate.of(1899,12,30).plusDays(serial.toLong())}else LocalDate.parse(get(columns.date),fmt)
   StatementRow(rowNumber,date,movement,reference,balance,get(columns.description).take(150))
  }
 }
}

data class StatementExisting(val id:String,val date:LocalDate,val movement:Money,val reference:String?,val balance:Money?)
enum class StatementMatchStatus{LINK,ADD,REVIEW}
data class StatementMatchResult(val row:StatementRow,val status:StatementMatchStatus,val existingId:String?=null,val reason:String="")
/** Conservative planning only. A caller must apply a plan atomically against the same ledger revision. */
object StatementMatcher{
 private fun ref(s:String?)=s?.trim()?.uppercase(Locale.ROOT)?.ifBlank{null}
 fun plan(rows:List<StatementRow>,existing:List<StatementExisting>):List<StatementMatchResult>{
  require(rows.size<=50000&&existing.size<=50000&&existing.map{it.id}.distinct().size==existing.size)
  val existingByRef=existing.filter{ref(it.reference)!=null}.groupBy{ref(it.reference)}
  val existingByFacts=existing.groupBy{it.date to it.movement}
  val rowRefs=rows.mapNotNull{ref(it.reference)}.groupingBy{it}.eachCount()
  val rowFacts=rows.groupingBy{it.date to it.movement}.eachCount()
  val proposed=rows.map{row->
   val r=ref(row.reference)
   val byRef=if(r==null)emptyList()else existingByRef[r].orEmpty()
   val byFacts=existingByFacts[row.date to row.movement].orEmpty()
   when{
    r!=null&&(rowRefs[r]?:0)>1->StatementMatchResult(row,StatementMatchStatus.REVIEW,reason="repeated statement reference")
    byRef.size==1&&byRef.single().movement==row.movement&&byRef.single().date==row.date->StatementMatchResult(row,StatementMatchStatus.LINK,byRef.single().id)
    byRef.isNotEmpty()->StatementMatchResult(row,StatementMatchStatus.REVIEW,reason="reference conflict")
    byFacts.isEmpty()&&(r!=null||(rowFacts[row.date to row.movement]?:0)==1)->StatementMatchResult(row,StatementMatchStatus.ADD)
    byFacts.size==1&&row.balance!=null&&byFacts.single().balance==row.balance&&(r==null||ref(byFacts.single().reference)==null)&&(rowFacts[row.date to row.movement]?:0)==1->StatementMatchResult(row,StatementMatchStatus.LINK,byFacts.single().id)
    else->StatementMatchResult(row,StatementMatchStatus.REVIEW,reason="ambiguous matching evidence")
   }
  }
  val duplicateLinks=proposed.mapNotNull{it.existingId}.groupingBy{it}.eachCount()
  return proposed.map{result->if(result.existingId!=null&&(duplicateLinks[result.existingId]?:0)>1)result.copy(status=StatementMatchStatus.REVIEW,existingId=null,reason="multiple rows match one ledger entry")else result}
 }
}
