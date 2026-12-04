package app.mali.sms
import app.mali.money.*
import java.security.MessageDigest
import java.util.Locale
sealed interface ParseResult{
 data class Candidate(val money:Money,val income:Boolean,val merchant:String,val confidence:String="explicit") :ParseResult
 data class Review(val reason:String):ParseResult
 data object Ignored:ParseResult
}
class SmsParser(private val senders:Set<String>,private val ignored:Set<String> = emptySet()){
 fun parse(sender:String,body:String):ParseResult{
  if(sender.trim().uppercase(Locale.ROOT) !in senders.map{it.trim().uppercase(Locale.ROOT)})return ParseResult.Ignored
  if(body.length>2000)return ParseResult.Review("length")
  val text=body.trim().replace(Regex("\\s+")," ")
  if(Regex("(?i)\\bOTP\\b|verification code|one.time password|رمز التحقق|كلمة مرور|קוד אימות|advertisement|إعلان|عرض ترويجي|פרסומת").containsMatchIn(text))return ParseResult.Ignored
  if(ruleKey(sender,text) in ignored)return ParseResult.Ignored
  val incoming=Regex("(?i)^(?:received|credited|deposit|تم إيداع|تم استلام|إيداع|זיכוי)(?:\\s|$)").containsMatchIn(text)
  val outgoing=Regex("(?i)^(?:purchase|paid|debited|تم خصم|خصم|شراء|חיוב)(?:\\s|$)").containsMatchIn(text)
  if(incoming==outgoing)return ParseResult.Review("direction")
  val codes=Currency.entries.joinToString("|"){it.name}
  val pattern=Regex("(?i)(?:($codes|₪|شيكل|دولار|دينار|ש[\"״]ח)\\s*([0-9٠-٩۰-۹][0-9٠-٩۰-۹.,٫٬]*)|([0-9٠-٩۰-۹][0-9٠-٩۰-۹.,٫٬]*)\\s*($codes|₪|شيكل|دولار|دينار|ש[\"״]ח))")
  val amounts=pattern.findAll(text).toList()
  if(amounts.size!=1)return ParseResult.Review("amount")
  val a=amounts.single();val token=(a.groups[1]?.value?:a.groups[4]?.value.orEmpty()).uppercase(Locale.ROOT)
  val currency=when(token){"ILS","₪","شيكل","ש\"ח","ש״ח"->Currency.ILS;"USD","دولار"->Currency.USD;"JOD","دينار"->Currency.JOD;else->runCatching{Currency.valueOf(token)}.getOrNull()?:return ParseResult.Review("currency")}
  val number=a.groups[2]?.value?:a.groups[3]?.value.orEmpty()
  val money=runCatching{Money.parse(number,currency)}.getOrNull()?:return ParseResult.Review("precision")
  if(money.minor<=0)return ParseResult.Review("amount")
  val merchant=Regex("(?i)(?:\\s(?:at|from|لدى|من|ب|ב)\\s)(.+)$").find(text)?.groupValues?.get(1)?.trim().orEmpty()
  if(merchant.isBlank()||merchant.length>100)return ParseResult.Review("merchant")
  return ParseResult.Candidate(money,incoming,merchant)
 }
 companion object{
  private fun sha(s:String)=MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(it)}
  fun ruleKey(sender:String,body:String):String=sha(sender.trim().uppercase(Locale.ROOT)+"\u0000"+body.trim().lowercase(Locale.ROOT).replace(Regex("[0-9٠-٩۰-۹]+(?:[.,٫٬][0-9٠-٩۰-۹]+)*"),"#").replace(Regex("\\s+")," "))
  fun eventKey(sender:String,body:String):String=sha(sender.trim().uppercase(Locale.ROOT)+"\u0000"+body.trim())
 }
}
