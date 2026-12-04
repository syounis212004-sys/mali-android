package app.mali
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry
import app.mali.data.*
import app.mali.ledger.*
import app.mali.money.*
import java.time.LocalDate
@RunWith(AndroidJUnit4::class)
class LocalStatementTest{
 private fun book(formula:Boolean=false):ByteArray{
  val out=ByteArrayOutputStream()
  ZipOutputStream(out).use{z->
   fun add(path:String,xml:String){z.putNextEntry(ZipEntry(path));z.write(xml.toByteArray());z.closeEntry()}
   add("xl/workbook.xml","""<workbook xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Demo" sheetId="1" r:id="rId1"/></sheets></workbook>""")
   add("xl/_rels/workbook.xml.rels","""<Relationships><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>""")
   add("xl/sharedStrings.xml","""<sst><si><t>date</t></si><si><t>amount</t></si></sst>""")
   add("xl/worksheets/sheet1.xml","""<worksheet><sheetData><row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c></row><row r="2"><c r="A2" t="inlineStr"><is><t>2026-12-01</t></is></c><c r="B2">${if(formula)"<f>1+1</f>"else ""}<v>-12.50</v></c></row></sheetData></worksheet>""")
  };return out.toByteArray()
 }
 @Test fun readsXlsxValuesAndRejectsFormula(){
  val table=LocalXlsx.table(book().inputStream())
  val row=StatementCsv.decode(table,StatementColumns(0,signedAmount=1),Currency.ILS).single()
  assertEquals(-1250L,row.movement.minor)
  assertTrue(runCatching{LocalXlsx.table(book(true).inputStream())}.isFailure)
 }
 @Test fun noReferenceReimportIsLinkedNotAdded(){
  val a=Account("a","Demo","ILS","BANK")
  val row=StatementRow(2,LocalDate.now().minusDays(1),Money(Currency.ILS,-1000),null,null,"Demo")
  val s=Snapshot(accounts=listOf(a))
  val first=LocalStatementImport.plan(s,a,listOf(row))
  assertEquals(1,first.entries.size)
  val second=LocalStatementImport.plan(s.copy(entries=first.entries),a,listOf(row))
  assertEquals(0,second.entries.size)
  assertEquals(StatementMatchStatus.LINK,second.results.single().status)
 }
}
