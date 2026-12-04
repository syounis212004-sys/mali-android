package app.mali
import app.mali.ledger.*
import app.mali.money.*
import java.math.BigInteger

/** Checks adjacent balances in supplied row order. It never assumes a missing opening balance. */
data class StatementBalanceCheck(val checked:Int,val inconsistent:List<Int>,val orderKnown:Boolean)
object StatementBalances {
 fun inspect(rows:List<StatementRow>):StatementBalanceCheck{
  if(rows.size<2)return StatementBalanceCheck(0,emptyList(),true)
  val ascending=rows.zipWithNext().all{(a,b)->a.date<=b.date}
  val descending=rows.zipWithNext().all{(a,b)->a.date>=b.date}
  if(!ascending&&!descending)return StatementBalanceCheck(0,emptyList(),false)
  fun check(sequence:List<StatementRow>):StatementBalanceCheck{
   var count=0;val conflicts=mutableListOf<Int>()
   for((previous,next) in sequence.zipWithNext()){
    val before=previous.balance?:continue;val after=next.balance?:continue
    if(before.currency!=after.currency||next.movement.currency!=after.currency)continue
    count++
    val expected=BigInteger.valueOf(before.minor)+BigInteger.valueOf(next.movement.minor)
    if(expected!=BigInteger.valueOf(after.minor))conflicts.add(next.rowNumber)
   }
   return StatementBalanceCheck(count,conflicts,true)
  }
  if(ascending&&!descending)return check(rows)
  if(descending&&!ascending)return check(rows.asReversed())
  val forward=check(rows);val reverse=check(rows.asReversed())
  if(forward.checked>0&&forward.inconsistent.isEmpty())return forward
  if(reverse.checked>0&&reverse.inconsistent.isEmpty())return reverse
  // All same-day rows, unclear ordering: do not claim a definite mismatch direction.
  return StatementBalanceCheck(maxOf(forward.checked,reverse.checked),emptyList(),false)
 }
}
