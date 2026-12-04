package app.mali.sms
import app.mali.money.*
import java.security.MessageDigest
import java.util.Locale
sealed interface BankResult {
 data object Ignored:BankResult
 data class Review(val reason:String):BankResult
 data class Candidate(val amount:Money,val income:Boolean,val merchant:String,val suffix:String?,val reference:String?,val balance:Money?,val fee:Money?,val transfer:Boolean=false,val refund:Boolean=false,val originalReference:String?=null):BankResult
}
object BankParser {
 fun sender(value:String)=value.trim().uppercase(Locale.ROOT)
 fun normalize(body:String)=body.map{c->when(c){in '٠'..'٩'->'0'+(c-'٠');in '۰'..'۹'->'0'+(c-'۰');'٫'->'.';'٬'->',';else->c}}.joinToString("").replace(Regex("[\\u200e\\u200f\\u202a-\\u202e\\u2066-\\u2069]"),"").trim()
 private val sensitivePattern=Regex("(?i)\\bOTP\\b|verification\\s+code|one[ -]?time (?:password|code)|security code|passcode|authentication code|login code|confirmation code|do not share (?:this|your) code|رمزك|رمز الأمان|الرقم السري|كود (?:التحقق|التأكيد|الدخول)|رمز\\s*(?:التحقق|التأكيد|الدخول)|كلمة مرور|קוד\\s*(?:אימות|חד פעמי)|advertisement|special offer|إعلان|عرض ترويجي|פרסומת")
 private fun matchingText(body:String)=normalize(body).replace(Regex("[أإآ]"),"ا").replace(Regex("[\u0640\u064b-\u065f\u200b-\u200d\ufeff]"),"")
 fun sensitive(body:String)=sensitivePattern.containsMatchIn(normalize(body))||sensitivePattern.containsMatchIn(matchingText(body))||Regex("(?i)لا تشارك الرمز|رمز مؤقت|كود مؤقت|do not share|اعلان|رمز الامان").containsMatchIn(matchingText(body))
 private val token=Currency.entries.joinToString("|"){it.name}+"|NIS|₪|شيكل|شيقل|ش\\.ج|دولار|دينار|د\\.أ|JD|ש[\"״]ח|\\$"
 private val number="[+-]?[0-9][0-9,]*(?:\\.[0-9]+)?"
 private val moneyPattern=Regex("(?i)(?:($token)\\s*($number)|($number)\\s*($token))(?![A-Za-z0-9])")
 private val balanceLabel=Regex("(?i)(?:available balance|remaining balance|balance after transaction|balance|(?:الرصيد(?: المتاح| المتبقي| الحالي)?|رصيدك(?: الحالي| المتاح| المتبقي)?)|יתרה(?: זמינה)?)\\s*[:=]?\\s*$")
 private val feeLabel=Regex("(?i)(?:fee|fees|commission|رسوم|عمولة|עמלה)\\s*[:=]?\\s*$")
 private val credit=Regex("(?i)\\b(?:received|credited|deposit(?:ed)?)\\b|تم [إا]يداع|تم استلام|[إا]يداع|זיכוי")
 private val debit=Regex("(?i)\\b(?:purchase|paid|debited|debit)\\b|تم خصم|خصم|شراء|تم دفع|تم سحب|تم تسديد|חיוב")
 private val exceptional=Regex("(?i)\\b(?:reversal|reversed|pending|hold|declined|cancelled|failed|unsuccessful)\\b|[إا]لغاء|معلق|مرفوض|فشل|ביטול")
 private val transferMarker=Regex("(?i)\\btransfer\\b|تحويل|حوالة|העברה")
 private val refundMarker=Regex("(?i)\\brefund(?:ed)?\\b|استرداد|استرجاع|החזר")
 private val transferIn=Regex("(?i)\\b(?:transfer in|incoming transfer)\\b|حوالة واردة|تحويل وارد|העברה נכנסת")
 private val transferOut=Regex("(?i)\\b(?:transfer out|outgoing transfer)\\b|حوالة صادرة|تحويل صادر|העברה יוצאת")
 private val referenceRegex=Regex("(?i)(?:\\bref(?:erence)?\\b|مرجع|رقم العملية|אסמכתא)\\s*[:# ]+([A-Za-z0-9-]{3,60})")
 fun isExceptional(body:String)=exceptional.containsMatchIn(normalize(body))||exceptional.containsMatchIn(matchingText(body))
 fun eligible(body:String)=body.length in 1..4096&&!sensitive(body)&&normalize(body).let{moneyPattern.containsMatchIn(it)||credit.containsMatchIn(it)||debit.containsMatchIn(it)||transferMarker.containsMatchIn(it)||refundMarker.containsMatchIn(it)}

 private fun money(m:MatchResult):Money{
  val t=(m.groups[1]?.value?:m.groups[4]!!.value).uppercase(Locale.ROOT)
  val c=when(t){"ILS","NIS","₪","شيكل","شيقل","ش.ج","ש\"ח","ש״ח"->Currency.ILS;"USD","دولار","$"->Currency.USD;"JOD","JD","دينار","د.أ"->Currency.JOD;else->Currency.valueOf(t)}
  return Money.parse(m.groups[2]?.value?:m.groups[3]!!.value,c)
 }
 fun parse(body:String):BankResult{
  if(sensitive(body))return BankResult.Ignored
  if(body.length !in 1..4096)return BankResult.Review("length")
  val t=normalize(body)
  if(isExceptional(body))return BankResult.Review("transfer/refund/pending")
  val transfer=transferMarker.containsMatchIn(t);val refund=refundMarker.containsMatchIn(t)
  if(transfer&&refund)return BankResult.Review("direction")
  // A transfer notice with an amount followed by "to/from" has an explicit direction.
  // A bare transfer without either direction remains in review.
  val firstAmount=moneyPattern.find(t)
  val walletTail=firstAmount?.takeIf{transfer&&Regex("(?:^|[،,.:]\\s*)تم\\s+تحويل(?:\\s+مبلغ)?\\s*$").containsMatchIn(t.substring(0,it.range.first))}?.let{t.substring(it.range.last+1).trim()}
  val walletOut=walletTail?.let{Regex("^(?:إلى|الى|الی)\\s+").containsMatchIn(it)}==true
  val walletIn=walletTail?.let{Regex("^من\\s+").containsMatchIn(it)}==true
  val incoming=credit.containsMatchIn(t)||(transfer&&transferIn.containsMatchIn(t))||walletIn||refund;val outgoing=debit.containsMatchIn(t)||(transfer&&transferOut.containsMatchIn(t))||walletOut
  if(incoming==outgoing)return BankResult.Review("direction")
  val fields=mutableMapOf<String,Money>()
  for(m in moneyPattern.findAll(t)){
   val before=t.substring(0,m.range.first).takeLast(80)
   val kind=when{balanceLabel.containsMatchIn(before)->"balance";feeLabel.containsMatchIn(before)->"fee";else->"amount"}
   val value=runCatching{money(m)}.getOrNull()?:return BankResult.Review("precision")
   if(fields.put(kind,value)!=null)return BankResult.Review("ambiguous amount")
  }
  val amount=fields["amount"]?:return BankResult.Review("amount")
  if((fields["fee"]?.minor?:0L)<0L)return BankResult.Review("fee")
  if(fields["fee"]?.minor==0L)fields.remove("fee")
  if(amount.minor<=0||fields.values.any{it.currency!=amount.currency})return BankResult.Review("currency/amount")
  val suffix=Regex("(?i)(?:ending(?: in)?|last four|المنتهي(?:ة)?\\s*(?:بـ|ب)?|المُنتهية|מסתיים)\\s*[:#* ]*([0-9]{4})(?![0-9])").find(t)?.groupValues?.get(1)
  val references=referenceRegex.findAll(t).toList()
  val originalPattern=Regex("(?i)(?:original|purchase|الأصلي|الاصلية|מקורי)\\s*$")
  val original=references.firstOrNull{originalPattern.containsMatchIn(t.substring(0,it.range.first).takeLast(40))}?.groupValues?.get(1)
  val ref=references.firstOrNull{!originalPattern.containsMatchIn(t.substring(0,it.range.first).takeLast(40))}?.groupValues?.get(1)
  val walletParty=walletTail?.takeIf{walletOut||walletIn}?.replaceFirst(Regex("^(?:إلى|الى|الی|من)\\s+"),"")?.split(Regex("\\s+(?:رصيدك|الرصيد|رسوم|عمولة|مرجع|رقم العملية|[Rr]ef(?:erence)?)(?=\\s|[:;.,]|$)|[;\\n]"),limit=2)?.firstOrNull()?.trim()?.trimEnd('.')?.replace(Regex("\\s+")," ")?.take(100)
  val merchant=walletParty?:Regex("(?i)(?:\\bat\\b|\\bfrom\\b|لدى|من|בית העסק)\\s+([^.;\\n]{1,100})").find(t)?.groupValues?.get(1)?.split(Regex("(?i)\\s+(?:Ref(?:erence)?|الرصيد|رصيدك|رسوم|عمولة|مرجع|رقم العملية)(?=\\s|[:;.,]|$)"),limit=2)?.firstOrNull()?.trim().orEmpty()
  return BankResult.Candidate(amount,incoming,merchant,suffix,ref,fields["balance"],fields["fee"],transfer,refund,original)
 }
 private fun hash(s:String)=MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(it)}
 fun eventId(sender:String,date:Long,body:String)=hash(sender(sender)+"\u0000"+date+"\u0000"+body)
 fun template(sender:String,body:String)=SmsParser.ruleKey(sender,referenceRegex.replace(normalize(body),"ref:#"))
 fun merchantKey(sender:String,merchant:String,currency:Currency)=hash("merchant\u0000"+sender(sender)+"\u0000"+normalize(merchant).lowercase(Locale.ROOT)+"\u0000"+currency.name)
 fun referenceId(sender:String,account:String,ref:String)=hash(sender(sender)+"\u0000"+account+"\u0000"+ref.uppercase(Locale.ROOT))
}
