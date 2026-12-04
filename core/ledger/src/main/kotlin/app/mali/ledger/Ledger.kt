package app.mali.ledger
import app.mali.money.*
import java.math.BigInteger
enum class Kind{OPENING,INCOME,EXPENSE,TRANSFER,REFUND,FX_OUT,FX_IN,UNCLASSIFIED_OUT,UNCLASSIFIED_IN,BALANCE_ADJUSTMENT,INTERNAL_TRANSFER_OUT,INTERNAL_TRANSFER_IN}
data class Posting(val accountId:String,val money:Money)
data class Journal(val id:String,val kind:Kind,val amount:Money,val postings:List<Posting>){
 init { require(id.isNotBlank() && postings.size>=2 && postings.all{it.accountId.isNotBlank() && it.money.currency==amount.currency}); require(postings.fold(BigInteger.ZERO){a,p->a+BigInteger.valueOf(p.money.minor)}==BigInteger.ZERO) }
 companion object{
  fun create(id:String,account:String,other:String?,kind:Kind,amount:Money):Journal{
   require(account.isNotBlank() && !account.startsWith("@"))
   require(kind==Kind.OPENING || (kind==Kind.BALANCE_ADJUSTMENT && amount.minor!=0L) || amount.minor>0)
   require(amount.minor!=Long.MIN_VALUE)
   val first=if(kind==Kind.EXPENSE||kind==Kind.TRANSFER||kind==Kind.FX_OUT||kind==Kind.UNCLASSIFIED_OUT||kind==Kind.INTERNAL_TRANSFER_OUT) -amount else amount
   val counter=when(kind){Kind.OPENING->"@opening";Kind.INCOME->"@income";Kind.EXPENSE->"@expense";Kind.REFUND->"@expense";Kind.UNCLASSIFIED_OUT,Kind.UNCLASSIFIED_IN->"@unclassified";Kind.BALANCE_ADJUSTMENT->"@adjustment";Kind.INTERNAL_TRANSFER_OUT,Kind.INTERNAL_TRANSFER_IN->"@transfer";Kind.FX_OUT,Kind.FX_IN->"@fx";Kind.TRANSFER->{require(other!=null && other!=account && !other.startsWith("@") && other.isNotBlank());other}}
   return Journal(id,kind,amount,listOf(Posting(account,first),Posting(counter,-first)))
  }
 }
}
object Ledger{
 fun balance(account:String,currency:Currency,entries:List<Journal>):Money=Money(currency,entries.asSequence().flatMap{it.postings.asSequence()}.filter{it.accountId==account&&it.money.currency==currency}.fold(BigInteger.ZERO){a,p->a+BigInteger.valueOf(p.money.minor)}.toCheckedLong())
 fun total(kind:Kind,currency:Currency,entries:List<Journal>):Money=Money(currency,entries.filter{(it.kind==kind||(kind==Kind.EXPENSE&&it.kind==Kind.REFUND))&&it.amount.currency==currency}.fold(BigInteger.ZERO){a,j->a+BigInteger.valueOf(j.amount.minor).let{if(kind==Kind.EXPENSE&&j.kind==Kind.REFUND)it.negate()else it}}.toCheckedLong())
}

// BigInteger.longValueExact() is unavailable on Android API 29.
private fun BigInteger.toCheckedLong(): Long {
 if (bitLength() > 63) throw ArithmeticException("Money exceeds signed 64-bit range")
 return toLong()
}
