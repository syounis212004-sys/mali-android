package app.mali.sms
import org.junit.Assert.*
import org.junit.Test
class FinancialFingerprintTest{
 @Test fun portableAndKeyed(){val a="01".repeat(32);val b="02".repeat(32);val text="Purchase ILS 15.00"
  assertEquals(FinancialFingerprint.body(a,"BOP",text),FinancialFingerprint.body(a," bop ",text))
  assertNotEquals(FinancialFingerprint.body(a,"BOP",text),FinancialFingerprint.body(b,"BOP",text))
  assertNotEquals(FinancialFingerprint.body(a,"BOP",text),FinancialFingerprint.body(a,"OTHER",text))
  assertEquals(64,FinancialFingerprint.body(a,"BOP",text).length)
 }
}
