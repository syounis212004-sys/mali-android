package app.mali.sms
/** Explicit financial facts and approval are mandatory; delivery IDs are not transaction IDs.
 * Reference-free deliveries may post only after the caller excludes ambiguous matching
 * ledger/pending evidence. Manual pastes remain review-only. */
object AutoDecisionPolicy{
 fun canPostClear(p:BankResult.Candidate,sourceApproved:Boolean,possibleDuplicate:Boolean,stableDelivery:Boolean):Boolean =
  sourceApproved&&!possibleDuplicate&&p.amount.minor>0&&(!p.reference.isNullOrBlank()||stableDelivery)&&!p.transfer&&!p.refund&&p.fee==null
 /** One confirmed leg is a real movement even if its purpose or matching leg is unknown. */
 fun canPostUnclassifiedTransfer(p:BankResult.Candidate,sourceApproved:Boolean,possibleDuplicate:Boolean,stableDelivery:Boolean):Boolean =
  p.transfer&&!p.refund&&p.fee==null&&canPostClear(p.copy(transfer=false),sourceApproved,possibleDuplicate,stableDelivery)
 fun canPostReferenceBacked(p:BankResult.Candidate,sourceApproved:Boolean,possibleDuplicate:Boolean):Boolean =
  canPostClear(p,sourceApproved,possibleDuplicate,false)
}
