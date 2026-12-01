package app.mali
import app.mali.data.*
import org.junit.Test
import org.junit.Assert.*
class BankBackupTest{
 @Test fun roundTripBankData(){
  val a=Account("a","Synthetic","ILS","BANK")
  val s=Snapshot(accounts=listOf(a),senders=listOf(BankSender("DEMO","DEMO","a","1234",true)),sms=listOf(BankEvent("a".repeat(64),"DEMO","Purchase ILS 10 at SHOP",1)),templates=listOf(BankTemplate("b".repeat(64),"DEMO","Food",true)))
  assertEquals(s,BackupCodec.decode(BackupCodec.encode(s)))
 }
 @Test fun oldBackupReadable(){val b="""{"format":1,"accounts":[],"entries":[],"budgets":[],"rules":[]}""";assertEquals(Snapshot(),BackupCodec.decode(b.toByteArray()))}
}
