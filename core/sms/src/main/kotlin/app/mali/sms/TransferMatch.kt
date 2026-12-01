package app.mali.sms
import app.mali.money.Money
data class TransferCandidate(val id:String,val account:String,val amount:Money,val incoming:Boolean,val reference:String?,val date:Long)
object TransferMatch{
 fun compatible(a:TransferCandidate,b:TransferCandidate):Boolean{
  if(a.id==b.id||a.account==b.account||a.incoming==b.incoming||a.reference.isNullOrBlank()||!a.reference.equals(b.reference,true)||a.date<0||b.date<0)return false
  if(kotlin.math.abs(a.date-b.date)>86400000L)return false
  return a.amount.currency!=b.amount.currency||a.amount==b.amount
 }
 fun unique(a:TransferCandidate,all:List<TransferCandidate>):TransferCandidate?{
  val b=all.filter{compatible(a,it)}.singleOrNull()?:return null
  return b.takeIf{all.filter{compatible(b,it)}.singleOrNull()?.id==a.id}
 }
}
