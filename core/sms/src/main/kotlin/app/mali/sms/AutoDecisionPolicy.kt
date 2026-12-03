package app.mali.sms
/** Explicit financial facts and approval are mandatory; delivery IDs are not transaction IDs.
 * Reference-free deliveries may post only after the caller excludes ambiguous matching
 * ledger/pending evidence. Manual pastes remain review-only. */
object AutoDecisionPolicy{
 fun canPostClear(p:BankResult.Candidate,sourceApproved:Boolean,possibleDuplicate:Boolean,stableDelivery:Boolean):Boolean =
  sourceApproved&&!possibleDuplicate&&p.amount.minor>0&&(!p.reference.isNullOrBlank()||stableDelivery)&&!p.transfer&&!p.refund&&p.fee==null
 fun canPostReferenceBacked(p:BankResult.Candidate,sourceApproved:Boolean,possibleDuplicate:Boolean):Boolean =
  canPostClear(p,sourceApproved,possibleDuplicate,false)
}
