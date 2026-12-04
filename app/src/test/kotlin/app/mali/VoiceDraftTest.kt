package app.mali
import org.junit.Test
import org.junit.Assert.*
import app.mali.money.*
class VoiceDraftTest{
 @Test fun singleNumericDraftOnly(){
  assertEquals("12.50" to "طعام",VoiceDraft.parse("طعام ١٢٫٥٠",Currency.ILS))
  assertNull(VoiceDraft.parse("طعام 12 و 20",Currency.ILS))
  assertNull(VoiceDraft.parse("طعام عشرة",Currency.ILS))
 }
}
