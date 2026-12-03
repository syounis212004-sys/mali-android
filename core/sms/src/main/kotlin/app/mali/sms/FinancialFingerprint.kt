package app.mali.sms
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
object FinancialFingerprint{
 fun body(secret:String,sender:String,text:String):String{
  require(secret.matches(Regex("[a-f0-9]{64}")))
  val key=ByteArray(32){i->secret.substring(i*2,i*2+2).toInt(16).toByte()}
  return try{
   val mac=Mac.getInstance("HmacSHA256")
   mac.init(SecretKeySpec(key,"HmacSHA256"))
   mac.doFinal(("mali:body:v1\u0000"+BankParser.sender(sender)+"\u0000"+BankParser.normalize(text)).toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(it)}
  }finally{key.fill(0)}
 }
}
