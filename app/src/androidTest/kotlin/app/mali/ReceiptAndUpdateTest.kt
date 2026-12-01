package app.mali
import app.mali.data.*
import org.junit.Test
import org.junit.Assert.*
class ReceiptAndUpdateTest{
 @Test fun receiptAuthenticatedAndBoundToEntry(){
  val raw="Synthetic image".toByteArray();val r=ReceiptCrypto.create("entry",raw)
  assertArrayEquals(raw,ReceiptCrypto.open(r));assertFalse(r.encrypted.contains("Synthetic"))
  assertTrue(runCatching{ReceiptCrypto.open(r.copy(entryId="other"))}.isFailure)
 }
 @Test fun localUpdateRejectsDifferentKeyPackageAndDowngrade(){
  LocalUpdate.verifyIdentity("app.mali","app.mali",3,2,setOf("a"),setOf("a"))
  assertTrue(runCatching{LocalUpdate.verifyIdentity("app.mali","app.mali",3,2,setOf("b"),setOf("a"))}.isFailure)
  assertTrue(runCatching{LocalUpdate.verifyIdentity("other","app.mali",3,2,setOf("a"),setOf("a"))}.isFailure)
  assertTrue(runCatching{LocalUpdate.verifyIdentity("app.mali","app.mali",2,2,setOf("a"),setOf("a"))}.isFailure)
 }
}
