package app.mali.sms
/** First-stage AUTO-FIRST policy. Reference-free and fee-bearing operations remain guarded
 * until durable cross-channel identity and fee semantics are implemented. */
object AutoDecisionPolicy{
 fun canPostReferenceBacked(p:BankResult.Candidate,sourceApproved:Boolean,possibleDuplicate:Boolean):Boolean =
  sourceApproved&&!possibleDuplicate&&p.amount.minor>0&&!p.reference.isNullOrBlank()&&!p.transfer&&!p.refund&&p.fee==null
}
