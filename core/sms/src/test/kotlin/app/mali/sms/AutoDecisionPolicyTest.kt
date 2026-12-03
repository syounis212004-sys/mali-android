package app.mali.sms
import org.junit.Test
import org.junit.Assert.*
class AutoDecisionPolicyTest{
 private fun parse(s:String)=BankParser.parse(s) as BankResult.Candidate
 @Test fun firstClearTemplateWithBalance(){assertTrue(AutoDecisionPolicy.canPostReferenceBacked(parse("Purchase ILS 10.00. Balance ILS 90.00. Ref: DEMO01"),true,false))}
 @Test fun requiresApprovedSource(){assertFalse(AutoDecisionPolicy.canPostReferenceBacked(parse("Purchase ILS 10.00. Ref: DEMO01"),false,false))}
 @Test fun stableNotificationWithoutReference(){val p=parse("Purchase ILS 10.00");assertTrue(AutoDecisionPolicy.canPostClear(p,true,false,true));assertFalse(AutoDecisionPolicy.canPostClear(p,true,true,true))}
 @Test fun referenceFreeApprovedSmsCanPostButSimilarityBlocks(){val p=parse("Purchase ILS 17.50");assertTrue(AutoDecisionPolicy.canPostClear(p,true,false,true));assertFalse(AutoDecisionPolicy.canPostClear(p,true,true,true));assertFalse(AutoDecisionPolicy.canPostClear(p,false,false,true))}
 @Test fun uncertainOperationsStayGuarded(){
  assertFalse(AutoDecisionPolicy.canPostReferenceBacked(parse("Purchase ILS 10.00. Ref: DEMO01"),true,true))
  assertFalse(AutoDecisionPolicy.canPostReferenceBacked(parse("Purchase ILS 10.00"),true,false))
  assertFalse(AutoDecisionPolicy.canPostReferenceBacked(parse("Purchase ILS 10.00. Fee ILS 1.00. Ref: DEMO01"),true,false))
 }
}
