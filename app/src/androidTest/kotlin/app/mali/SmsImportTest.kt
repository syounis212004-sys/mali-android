package app.mali
import android.database.MatrixCursor
import org.junit.Test
import org.junit.Assert.*
import java.time.LocalDate
class SmsImportTest {
 @Test fun onlyApprovedBodiesAreReadAndSensitiveMessagesExcluded(){
  val queried=mutableListOf<Long>()
  val rows=MatrixCursor(arrayOf("_id","address","date","date_sent")).apply{
   addRow(arrayOf(1L,"  jawwal pay  ",100L,95L))
   addRow(arrayOf(2L,"Unapproved",101L,101L))
   addRow(arrayOf(3L,"BOP",102L,102L))
   addRow(arrayOf(4L,"BOP",50L,50L))
   addRow(arrayOf(5L,"BOP",200L,200L))
  }
  val batch=rows.use{SmsImport.collect(it,setOf("Jawwal Pay","BOP"),90L,200L){id->
   queried.add(id)
   when(id){1L->"تم تحويل ILS 12.50 الى مستفيد تجريبي رصيدك الحالي ILS 187.50";3L->"OTP 123456";else->error("unapproved row")}
  }}
  assertEquals(listOf(1L,3L),queried);assertEquals(1,batch.messages.size)
  assertEquals(95L,batch.messages.single().date);assertEquals(2,batch.matched);assertEquals(1,batch.skipped)
 }
 @Test fun localizedDatesAndExclusiveEnd(){
  assertEquals(LocalDate.of(2026,12,1),SmsImport.parseDate("٢٠٢٦-١٢-٠١"))
  assertTrue(runCatching{SmsImport.parseDate("2026-02-30")}.isFailure)
 }
}
