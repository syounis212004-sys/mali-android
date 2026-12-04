package app.mali
import app.mali.data.*
import app.mali.money.*
import app.mali.sms.*
import org.junit.Test
import org.junit.Assert.*
class VerifiedDirectionTest {
 @Test fun requiresIndependentReferencesAndBalanceEvidence(){
  val a=Account("a","Demo","ILS","BANK")
  val s=BankSender("sender","DEMO",a.id,null,true)
  fun raw(amount:Int,balance:Int,ref:String)="Operation ILS "+amount+".00 Balance ILS "+balance+".00 Ref: "+ref
  val raw1=raw(10,90,"REF111")
  val raw2=raw(20,70,"REF222")
  val raw3=raw(5,65,"REF333")
  val e1="a".repeat(64);val e2="b".repeat(64)
  val first=Entry("open","a",null,"OPENING","ILS",10000,"Opening","",1)
  val tx1=Entry("one","a",null,"EXPENSE","ILS",1000,"One","",10,e1)
  val tx2=Entry("two","a",null,"EXPENSE","ILS",2000,"Two","",20,e2)
  fun event(id:String,body:String,at:Long,entry:String,ref:String)=BankEvent(id,"DEMO",body,at,"POSTED","",entry,BankParser.referenceId("ACCOUNT","a",ref))
  val snap=Snapshot(accounts=listOf(a),entries=listOf(first,tx1,tx2),senders=listOf(s),sms=listOf(event(e1,raw1,10,"one","REF111"),event(e2,raw2,20,"two","REF222")))
  val p=VerifiedDirection.learn(snap,"DEMO","SMS",raw3,30)
  assertNotNull(p);assertFalse(checkNotNull(p).income);assertEquals(500L,p.amount.minor)
  assertNull(VerifiedDirection.learn(snap.copy(sms=snap.sms.take(1)),"DEMO","SMS",raw3,30))
  assertNull(VerifiedDirection.learn(snap,"DEMO","SMS",raw(5,66,"REF333"),30))
  assertNull(VerifiedDirection.learn(snap,"OTHER","SMS",raw3,30))
  assertNull(VerifiedDirection.learn(snap,"DEMO","SMS",raw3+" OTP 123",30))
 }
}
