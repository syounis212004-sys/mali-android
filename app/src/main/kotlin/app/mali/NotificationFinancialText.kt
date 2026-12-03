package app.mali
import app.mali.sms.*
object NotificationFinancialText{
 // Only consider content from a source checked before reading extras; never persist any sensitive field.
 fun select(parts:List<String>):String?{
  if(parts.any{BankParser.sensitive(it)})return null
  val texts=parts.filter{it.length in 1..4096}.distinct()
  // Never prefer a short completed-looking text when another field signals pending/failure.
  if(texts.any(BankParser::isExceptional))return texts.filter{BankParser.isExceptional(it)&&BankParser.eligible(it)}.maxByOrNull{it.length}
  val parsed=texts.map{it to BankParser.parse(it)}
  val clear=parsed.filter{it.second is BankResult.Candidate}
  if(clear.isNotEmpty()){
   val candidates=clear.map{it.second as BankResult.Candidate}
   if(candidates.map{it.amount to it.income}.distinct().size>1||
    candidates.mapNotNull{it.reference}.distinct().size>1||
    candidates.mapNotNull{it.balance}.distinct().size>1||
    candidates.mapNotNull{it.fee}.distinct().size>1||
    candidates.map{it.transfer to it.refund}.distinct().size>1)return null
   return clear.maxWithOrNull(compareBy<Pair<String,BankResult>>{
    val p=it.second as BankResult.Candidate
    (if(p.reference!=null)4 else 0)+(if(p.balance!=null)2 else 0)+(if(p.fee!=null)2 else 0)+(if(p.suffix!=null)1 else 0)
   }.thenBy{it.first.length})?.first
  }
  return texts.filter(BankParser::eligible).maxByOrNull{it.length}
 }
}
