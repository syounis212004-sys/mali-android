package app.mali.sms
enum class FeeMode{SEPARATE,INCLUDED}
object FeeSemantics{
 fun principal(amount:Long,fee:Long,income:Boolean,mode:FeeMode):Long{
  require(amount>0&&fee>0)
  val value=when(mode){FeeMode.SEPARATE->amount;FeeMode.INCLUDED->if(income)Math.addExact(amount,fee)else Math.subtractExact(amount,fee)}
  require(value>0);return value
 }
 fun infer(before:Long,amount:Long,fee:Long,reported:Long,income:Boolean):FeeMode? =
  FeeMode.entries.filter{mode->runCatching{
   val principal=principal(amount,fee,income,mode)
   Math.subtractExact(if(income)Math.addExact(before,principal)else Math.subtractExact(before,principal),fee)==reported
  }.getOrDefault(false)}.singleOrNull()
}
