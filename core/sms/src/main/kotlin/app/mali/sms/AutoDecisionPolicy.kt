package app.mali.sms
/** Explicit financial facts and approval are mandatory; delivery IDs are not transaction IDs.
 * Reference-free notifications may post only after the caller excludes ambiguous matching
 * ledger/pending evidence. Legacy SMS without a stable delivery identity remains guarded. */
object AutoDecisionPolicy{
 fun canPostClear(p:BankResult.Candidate,sourceApproved:Boolean,possibleDuplicate:Boolean,stableNotificationDelivery:Boolean):Boolean =
  sourceApproved&&!possibleDuplicate&&p.amount.minor>0&&(!p.reference.isNullOrBlank()||stableNotificationDelivery)&&!p.transfer&&!p.refund&&p.fee==null
 fun canPostReferenceBacked(p:BankResult.Candidate,sourceApproved:Boolean,possibleDuplicate:Boolean):Boolean =
  canPostClear(p,sourceApproved,possibleDuplicate,false)
}
