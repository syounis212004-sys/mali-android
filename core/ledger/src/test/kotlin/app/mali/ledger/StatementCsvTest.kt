package app.mali.ledger
import app.mali.money.*
import java.io.StringReader
import java.time.LocalDate
import org.junit.Test
import org.junit.Assert.*
class StatementCsvTest{
 @Test fun quotedArabicAndDebitCredit(){
  val rows=StatementCsv.table(StringReader("\uFEFFdate;debit;credit;currency;description;balance\r\n2026-12-01;12.50;;ILS;\"وصف; تجريبي \"\"خاص\"\"\";87.50\r\n"),';')
  val p=StatementCsv.decode(rows,StatementColumns(0,3,debit=1,credit=2,description=4,balance=5),Currency.ILS).single()
  assertEquals(-1250L,p.movement.minor);assertEquals(8750L,p.balance!!.minor)
  assertEquals("وصف; تجريبي \"خاص\"",p.description)
 }
 @Test fun ambiguousMoneyAndDateReject(){
  val cols=StatementColumns(0,1,debit=2,credit=3)
  assertTrue(runCatching{StatementCsv.decode(listOf(listOf("2026-12-01","ILS","10","20")),cols,Currency.ILS,headerRows=0)}.isFailure)
  assertTrue(runCatching{StatementCsv.decode(listOf(listOf("2026-02-30","ILS","10","")),cols,Currency.ILS,headerRows=0)}.isFailure)
  assertTrue(runCatching{StatementCsv.table(StringReader("\"unterminated"))}.isFailure)
 }
 @Test fun statementPlanLinksReferenceAndProtectsIdenticalMovements(){
  val d=LocalDate.of(2026,12,1);val m=Money(Currency.ILS,-1000)
  val p=StatementRow(2,d,m,"REF1",null,"Demo")
  val e=StatementExisting("entry1",d,m,"REF1",null)
  assertEquals(StatementMatchStatus.LINK,StatementMatcher.plan(listOf(p),listOf(e)).single().status)
  assertEquals(StatementMatchStatus.REVIEW,StatementMatcher.plan(listOf(p.copy(movement=Money(Currency.ILS,-2000))),listOf(e)).single().status)
  assertEquals(StatementMatchStatus.REVIEW,StatementMatcher.plan(listOf(p.copy(reference=null)),listOf(e)).single().status)
  assertEquals(listOf(StatementMatchStatus.ADD,StatementMatchStatus.ADD),StatementMatcher.plan(listOf(p,p.copy(rowNumber=3,reference="REF2")),emptyList()).map{it.status})
 }
}
