package app.mali
import app.mali.data.*
import app.mali.money.*
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipInputStream
import java.io.ByteArrayInputStream
import org.junit.Test
import org.junit.Assert.*
class ReportsTest{
 @Test fun reportFiltersAndExports(){
  val now=System.currentTimeMillis();val a=Account("a","Private account","ILS","BANK");val u=Account("u","Other","USD","BANK")
  val s=Snapshot(accounts=listOf(a,u),entries=listOf(Entry("1","a",null,"EXPENSE","ILS",1234,"Private title","Food",now),Entry("2","u",null,"EXPENSE","USD",500,"USD","Food",now),Entry("3","a",null,"REFUND","ILS",234,"Refund","Food",now,relatedId="1")))
  val today=LocalDate.now();val r=Reports.build(s,ReportFilter(today,today,Currency.ILS))
  assertEquals(1000L,r.expense.minor);assertEquals(2,r.lines.size)
  val csv=ByteArrayOutputStream();Reports.csv(r,true,csv);assertFalse(csv.toString("UTF-8").contains("Private title"));assertTrue(csv.toString("UTF-8").contains("12.34"))
  val x=ByteArrayOutputStream();Reports.xlsx(r,true,x);val names=mutableSetOf<String>();ZipInputStream(ByteArrayInputStream(x.toByteArray())).use{z->while(true){val e=z.nextEntry?:break;names.add(e.name)}}
  assertTrue("xl/worksheets/sheet1.xml" in names);assertTrue("[Content_Types].xml" in names)
  val pdf=ByteArrayOutputStream();Reports.pdf(r,true,pdf);assertTrue(pdf.toByteArray().copyOfRange(0,4).decodeToString()=="%PDF")
 }
}
