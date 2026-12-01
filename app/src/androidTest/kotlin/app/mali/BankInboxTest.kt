package app.mali
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
@RunWith(AndroidJUnit4::class)
class BankInboxTest{
 @Test fun encryptedQueueAllowsOnlyApprovedFinancialMessages(){
  val ctx=InstrumentationRegistry.getInstrumentation().targetContext
  val namespace="test-inbox-"+System.nanoTime();val inbox=BankInbox(ctx,namespace);val key=ByteArray(32){(it+1).toByte()};val privateKey=inbox.open(key)
  inbox.configure(true,setOf("TESTBANK"))
  try{
   assertFalse(inbox.capture(IncomingSms("OTHER",1,"Purchase ILS 5")))
   assertFalse(inbox.capture(IncomingSms("TESTBANK",2,"Your OTP is 123456")))
   val message=IncomingSms("TESTBANK",3,"Purchase ILS 5.00 at TEST SHOP")
   assertTrue(inbox.capture(message))
   val file=inbox.pending().last()
   assertFalse(file.readBytes().decodeToString().contains(message.body))
   assertEquals(message,inbox.read(file,privateKey))
   assertEquals(message,inbox.read(file,inbox.open(key)))
   inbox.acknowledge(file);assertFalse(file.exists())
  }finally{inbox.configure(false,emptySet());ctx.noBackupFilesDir.resolve(namespace).deleteRecursively()}
 }
}
