package app.mali
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.json.JSONObject
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
@RunWith(AndroidJUnit4::class)
class TemplateSignatureTest{
 @Test fun rejectsModifiedPayloadAndWrongKey(){
  val keys=KeyPairGenerator.getInstance("RSA").apply{initialize(2048)}.generateKeyPair()
  val payload="""{"schema":1,"version":2,"rules":[]}""".toByteArray()
  val sig=Signature.getInstance("SHA256withRSA").run{initSign(keys.private);update("MALI-TEMPLATES-V1\u0000".toByteArray());update(payload);sign()}
  fun envelope(p:ByteArray)=JSONObject().put("schema",1).put("payload",Base64.getEncoder().encodeToString(p)).put("signature",Base64.getEncoder().encodeToString(sig)).toString().toByteArray()
  assertEquals(2L,TemplatePacks.verify(envelope(payload),keys.public).version)
  assertTrue(runCatching{TemplatePacks.verify(envelope("""{"schema":1,"version":3,"rules":[]}""".toByteArray()),keys.public)}.isFailure)
  val other=KeyPairGenerator.getInstance("RSA").apply{initialize(2048)}.generateKeyPair()
  assertTrue(runCatching{TemplatePacks.verify(envelope(payload),other.public)}.isFailure)
 }
}
