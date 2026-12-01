package app.mali.sms
import app.mali.money.*
import org.junit.Test
import org.junit.Assert.*
class TransferMatchTest{
 @Test fun explicitTransferDirection(){val c=BankParser.parse("Transfer out ILS 50.00 Ref: ABC123") as BankResult.Candidate;assertTrue(c.transfer);assertFalse(c.income);assertEquals(5000L,c.amount.minor)}
 @Test fun matchingRequiresReferenceAndUniqueOppositeAccount(){
  val a=TransferCandidate("a","A",Money(Currency.ILS,5000),false,"REF",1)
  val b=TransferCandidate("b","B",Money(Currency.ILS,5000),true,"ref",2)
  assertEquals(b,TransferMatch.unique(a,listOf(a,b)))
  assertNull(TransferMatch.unique(a,listOf(a,b,b.copy(id="c",account="C"))))
  assertNull(TransferMatch.unique(a,listOf(a,b.copy(reference=null))))
  assertNull(TransferMatch.unique(a,listOf(a,b.copy(amount=Money(Currency.ILS,5100)))))
  assertEquals(b.copy(amount=Money(Currency.USD,1200)),TransferMatch.unique(a,listOf(a,b.copy(amount=Money(Currency.USD,1200)))))
 }
 @Test fun templateIgnoresVariableReference(){assertEquals(BankParser.template("BANK","Purchase ILS 10 at SHOP Ref: ABC123"),BankParser.template("BANK","Purchase ILS 20 at SHOP Ref: XYZ456"))}
 @Test fun negativeAmountDoesNotBecomeExpense(){assertTrue(BankParser.parse("Purchase ILS -10.00 at SHOP") is BankResult.Review)}
}
