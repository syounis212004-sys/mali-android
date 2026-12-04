package app.mali
import java.math.BigInteger
import java.math.BigDecimal
object AnalysisShare{
 fun text(r:FinancialReport):String{
  val scale=r.filter.currency.scale
  fun amount(n:Long)=BigDecimal.valueOf(n,scale).toPlainString()
  fun total(kind:String)=BigDecimal(r.lines.filter{it.kind==kind}.fold(BigInteger.ZERO){s,e->s+BigInteger.valueOf(e.amount.minor)},scale).toPlainString()
  return listOf("MALI_ANALYSIS_V1","Period: "+r.filter.from+" to "+r.filter.to,"Currency: "+r.filter.currency.name,"Confirmed income: "+amount(r.income.minor),"Net confirmed expense: "+amount(r.expense.minor),"Unclassified incoming: "+total("UNCLASSIFIED_IN"),"Unclassified outgoing: "+total("UNCLASSIFIED_OUT"),"Balance adjustments: "+total("BALANCE_ADJUSTMENT"),"Please analyze only these aggregates; distinguish confirmed from unclassified amounts and do not invent missing transactions. If I separately provide source statement rows, return JSON only as MALI_STATEMENT_V1: {\\\"schema\\\":\\\"MALI_STATEMENT_V1\\\",\\\"rows\\\":[{\\\"date\\\":\\\"YYYY-MM-DD\\\",\\\"currency\\\":\\\"ISO code\\\",\\\"amount\\\":\\\"signed decimal string\\\",\\\"reference\\\":\\\"optional\\\",\\\"balance\\\":\\\"optional decimal string\\\",\\\"description\\\":\\\"optional\\\"}]}. Do not derive transactions from aggregates.").joinToString("\n")
 }
}
