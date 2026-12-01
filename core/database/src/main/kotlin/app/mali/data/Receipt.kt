package app.mali.data
import androidx.room.*
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
@Entity(tableName="receipts",indices=[Index("entryId")])
data class Receipt(@PrimaryKey val id:String,val entryId:String,val key:String,val encrypted:String)
object ReceiptCrypto{
 const val maxImage=600000
 const val maxTotal=2400000
 private val random=SecureRandom()
 private fun enc(b:ByteArray)=Base64.getEncoder().encodeToString(b)
 private fun dec(s:String)=Base64.getDecoder().decode(s)
 fun create(entryId:String,image:ByteArray):Receipt{
  require(image.size in 1..maxImage);val id=UUID.randomUUID().toString()
  val key=ByteArray(32).also(random::nextBytes);val iv=ByteArray(12).also(random::nextBytes)
  try{
   val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,SecretKeySpec(key,"AES"),GCMParameterSpec(128,iv));c.updateAAD((id+":"+entryId).toByteArray())
   return Receipt(id,entryId,enc(key),enc(iv+c.doFinal(image)))
  }finally{key.fill(0)}
 }
 fun open(r:Receipt):ByteArray{
  require(r.key.length==44&&r.encrypted.length<=((maxImage+28+2)/3)*4)
  val key=dec(r.key);val blob=dec(r.encrypted)
  try{
   require(key.size==32&&blob.size in 29..maxImage+28)
   val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,SecretKeySpec(key,"AES"),GCMParameterSpec(128,blob.copyOfRange(0,12)));c.updateAAD((r.id+":"+r.entryId).toByteArray())
   return c.doFinal(blob,12,blob.size-12)
  }finally{key.fill(0)}
 }
 fun validate(s:Snapshot){
  require(s.receipts.size<=100&&s.receipts.map{it.id}.distinct().size==s.receipts.size)
  var total=0L
  for(r in s.receipts){
   require(r.id.length in 1..100&&s.entries.any{it.id==r.entryId})
   val bytes=open(r);total+=bytes.size;bytes.fill(0);require(total<=maxTotal)
  }
 }
}
class ReceiptRepository(private val db:MaliDatabase){
 suspend fun add(entryId:String,image:ByteArray)=db.withTransaction{
  val s=JournalRepository(db).snapshot();require(s.activeEntries.any{it.id==entryId})
  val r=ReceiptCrypto.create(entryId,image);ReceiptCrypto.validate(s.copy(receipts=s.receipts+r));db.dao().putReceipt(r)
 }
 suspend fun remove(id:String)=db.withTransaction{db.dao().removeReceipt(id)}
}
