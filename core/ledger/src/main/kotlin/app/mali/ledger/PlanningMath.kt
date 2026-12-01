package app.mali.ledger
import java.time.LocalDate
import java.time.YearMonth
data class FinancialPeriod(val start:LocalDate,val endExclusive:LocalDate)
object PlanningMath{
 private fun day(month:YearMonth,start:Int)=month.atDay(start.coerceAtMost(month.lengthOfMonth()))
 fun period(today:LocalDate,startDay:Int):FinancialPeriod{
  require(startDay in 1..31)
  val month=YearMonth.from(today)
  val anchor=if(today<day(month,startDay))month.minusMonths(1)else month
  return FinancialPeriod(day(anchor,startDay),day(anchor.plusMonths(1),startDay))
 }
 fun installments(total:Long,count:Int):List<Long>{
  require(count in 1..120&&total>=count)
  val q=total/count;val remainder=total%count
  return List(count){q+if(it.toLong()<remainder)1 else 0}
 }
 fun dates(first:LocalDate,count:Int):List<LocalDate>{
  require(count in 1..120)
  return List(count){i->day(YearMonth.from(first).plusMonths(i.toLong()),first.dayOfMonth)}
 }
 fun carry(limit:Long,spent:Long,enabled:Boolean):Long=if(enabled)Math.subtractExact(limit,spent).coerceAtLeast(0)else 0L
}
