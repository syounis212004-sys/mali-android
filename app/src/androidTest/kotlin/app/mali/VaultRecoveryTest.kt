package app.mali
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
@RunWith(AndroidJUnit4::class)
class VaultRecoveryTest{
 @Test fun recoveryPreservesDatabaseKeyAndSupportsArabicDigits(){
  val ctx=InstrumentationRegistry.getInstrumentation().targetContext;val vault=Vault(ctx,"-test-"+System.nanoTime())
  val raw=vault.setup("١٢٣٤٥٦".toCharArray())
  try{
   assertArrayEquals(raw,vault.unlock("123456".toCharArray()))
   val token=vault.createRecovery("١٢٣٤٥٦".toCharArray());assertEquals(43,token.length)
   assertTrue(runCatching{vault.recover("A".repeat(43),"654321".toCharArray())}.isFailure)
   assertArrayEquals(raw,vault.recover(token,"٦٥٤٣٢١".toCharArray()))
   assertArrayEquals(raw,vault.unlock("654321".toCharArray()))
   assertTrue(runCatching{vault.unlock("123456".toCharArray())}.isFailure)
  }finally{raw.fill(0);vault.destroy()}
 }
}
