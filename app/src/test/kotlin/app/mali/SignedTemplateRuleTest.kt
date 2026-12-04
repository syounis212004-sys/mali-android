package app.mali
import app.mali.sms.*
import org.junit.Test
import org.junit.Assert.*
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import org.json.JSONObject
class SignedTemplateRuleTest{
 @Test fun literalRulesOnlyClarifyDirectionForExactSender(){
  val pack=TemplatePack(1,listOf(LiteralBankRule("DEMO","تمت عملية تجريبية","DEBIT")))
  val text="تمت عملية تجريبية ILS 20.00 Ref: ABC123"
  assertTrue(BankParsing.parseWith(pack,"DEMO",text) is BankResult.Candidate)
  assertTrue(BankParsing.parseWith(pack,"OTHER",text) is BankResult.Review)
  assertEquals(BankResult.Ignored,BankParsing.parseWith(pack,"DEMO",text+" OTP 123456"))
  assertTrue(BankParsing.parseWith(pack,"DEMO",text+" ILS 40") is BankResult.Review)
 }
}
