package app.mali.sms
import org.junit.Test
import org.junit.Assert.*
class UnclassifiedTransferPolicyTest{
 @Test fun clearTransferPostsWithStableDelivery(){
  val out=BankParser.parse("تم تحويل ILS 50.00 إلى مستفيد تجريبي. رصيدك الحالي ILS 350.00") as BankResult.Candidate
  assertTrue(AutoDecisionPolicy.canPostUnclassifiedTransfer(out,true,false,true))
  assertFalse(AutoDecisionPolicy.canPostUnclassifiedTransfer(out,false,false,true))
  assertFalse(AutoDecisionPolicy.canPostUnclassifiedTransfer(out,true,true,true))
  assertFalse(AutoDecisionPolicy.canPostUnclassifiedTransfer(out,true,false,false))
 }
 @Test fun feeAndRefundRequireAdditionalEvidence(){
  val p=BankParser.parse("Outgoing transfer ILS 100. Fee ILS 20. Ref: DEMO1") as BankResult.Candidate
  assertFalse(AutoDecisionPolicy.canPostUnclassifiedTransfer(p,true,false,true))
  assertFalse(AutoDecisionPolicy.canPostUnclassifiedTransfer(p.copy(fee=null,refund=true),true,false,true))
 }
}
