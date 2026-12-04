package app.mali
import app.mali.money.Currency
import app.mali.ledger.*
import org.junit.Test
import org.junit.Assert.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.runner.RunWith
@RunWith(AndroidJUnit4::class)
class StructuredStatementTest{
 @Test fun strictRowsAndNoCommands(){
  val raw="""{"schema":"MALI_STATEMENT_V1","rows":[{"date":"2026-12-01","currency":"ILS","amount":"-12.50"}]}"""
  val table=StructuredStatement.table(raw,Currency.ILS)
  assertEquals(-1250L,StatementCsv.decode(table,StatementColumns(0,1,signedAmount=2),Currency.ILS).single().movement.minor)
  assertTrue(runCatching{StructuredStatement.table(raw.replace("\"-12.50\"","-12.50"),Currency.ILS)}.isFailure)
  assertTrue(runCatching{StructuredStatement.table(raw.replace("\"ILS\"","\"USD\""),Currency.ILS)}.isFailure)
  assertTrue(runCatching{StructuredStatement.table(raw.replace("\"amount\":","\"command\":\"erase\",\"amount\":"),Currency.ILS)}.isFailure)
 }
}
