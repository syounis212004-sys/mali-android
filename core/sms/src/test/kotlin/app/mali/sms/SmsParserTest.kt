package app.mali.sms
import app.mali.money.*
import org.junit.Assert.*
import org.junit.Test
class SmsParserTest {
 val parser=SmsParser(setOf("DEMO"))
 @Test fun arabicDebit4550(){val r=parser.parse("DEMO","تم خصم 45.50 شيكل لدى متجر تجريبي") as ParseResult.Candidate;assertEquals(4550L,r.money.minor);assertFalse(r.income)}
 @Test fun englishCredit50000(){val r=parser.parse("DEMO","Received USD 500.00 from DEMO SHOP") as ParseResult.Candidate;assertEquals(50000L,r.money.minor);assertTrue(r.income)}
 @Test fun hebrewJod1234(){val r=parser.parse("DEMO","חיוב JOD 1.234 ב DEMO SHOP") as ParseResult.Candidate;assertEquals(1234L,r.money.minor)}
 @Test fun balanceIsNotAmount(){assertTrue(parser.parse("DEMO","Balance ILS 1000.00") is ParseResult.Review)}
 @Test fun otpNeverStored(){assertTrue(parser.parse("DEMO","Your OTP is 321456") is ParseResult.Ignored)}
 @Test fun unknownSenderNotStored(){assertTrue(parser.parse("OTHER","Received USD 500.00") is ParseResult.Ignored)}
 @Test fun ambiguousCurrencyReview(){assertTrue(parser.parse("DEMO","Purchase ILS 10.00 USD 15.00") is ParseResult.Review)}
 @Test fun learnedIgnoreScoped(){val text="Purchase ILS 10.00 at DEMO SHOP";val rule=SmsParser.ruleKey("DEMO",text);val p=SmsParser(setOf("DEMO","OTHER"),setOf(rule));assertTrue(p.parse("DEMO","Purchase ILS 20.00 at DEMO SHOP") is ParseResult.Ignored);assertTrue(p.parse("OTHER",text) is ParseResult.Candidate)}
}
