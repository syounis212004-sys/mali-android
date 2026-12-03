package app.mali
import app.mali.sms.*
object NotificationFinancialText{
 // Only consider content from a source checked before reading extras; never persist any sensitive field.
 fun select(parts:List<String>):String?{
  if(parts.any{BankParser.sensitive(it)})return null
  val texts=parts.filter{it.length in 1..4096}.distinct()
  val parsed=texts.map{it to BankParser.parse(it)}
  val clear=parsed.filter{it.second is BankResult.Candidate}
  if(clear.isNotEmpty()){
   val candidates=clear.map{it.second as BankResult.Candidate}
   if(candidates.map{Triple(it.amount,it.income,it.reference)}.distinct().size>1)return null
   return clear.maxByOrNull{it.first.length}?.first
  }
  return texts.filter(BankParser::eligible).maxByOrNull{it.length}
 }
}
