package app.mali.data
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale
object PersonIdentity{
 fun display(name:String)=Normalizer.normalize(name,Normalizer.Form.NFC).trim().replace(Regex("\\s+")," ").take(100)
 private fun hash(s:String)=MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(it)}
 fun key(name:String):String=hash("person:"+display(name).lowercase(Locale.ROOT))
 fun separate(name:String,nonce:String):String=hash("separate:"+display(name)+":"+nonce)
 fun debtAccount(key:String,currency:String,receivable:Boolean)="person-debt:"+key.take(64)+":"+currency+":"+(if(receivable)"R"else"P")
}
