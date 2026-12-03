package app.mali
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import app.mali.sms.BankParser
import java.io.File
import java.security.*
import java.security.spec.*
import java.util.UUID
import javax.crypto.*
import javax.crypto.spec.*
import org.json.*
/** Receiver owns only public encryption key and independently encrypted allowlist. */
data class IncomingSms(val sender:String,val date:Long,val body:String,val channel:String="SMS",val deliveryKey:String?=null)
data class NotificationApproval(val signer:String,val approvedAt:Long)
class StaleBankEnvelope:Exception("Envelope belongs to another vault generation")
class BankInbox(private val context:Context,private val namespace:String="bank-inbox-v1"){
 private val root=File(context.noBackupFilesDir,namespace).apply{mkdirs()}
 private val keyFile=AtomicFile(File(root,"keys"))
 private val config=AtomicFile(File(root,"allow"))
 private val queue=File(root,"queue").apply{mkdirs()}
 private val alias="mali-sms-allow-"+namespace
 companion object {
  private val lock=Any()
  private val random=SecureRandom()
  private val oaep=OAEPParameterSpec("SHA-256","MGF1",MGF1ParameterSpec.SHA1,PSource.PSpecified.DEFAULT)
  private fun encrypt(key:SecretKey,plain:ByteArray,aad:String):ByteArray{
   val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key);c.updateAAD(aad.toByteArray());return c.iv+c.doFinal(plain)
  }
  private fun decrypt(key:SecretKey,blob:ByteArray,aad:String):ByteArray{
   require(blob.size>=28);val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,blob.copyOfRange(0,12)));c.updateAAD(aad.toByteArray());return c.doFinal(blob,12,blob.size-12)
  }
  private fun write(file:AtomicFile,data:ByteArray){val out=file.startWrite();try{out.write(data);file.finishWrite(out)}catch(e:Exception){file.failWrite(out);throw e}}
 }
 private fun allowKey(create:Boolean):SecretKey{
  val ks=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
  (ks.getKey(alias,null) as? SecretKey)?.let{return it}
  check(create)
  return KeyGenerator.getInstance("AES","AndroidKeyStore").run{
   init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());generateKey()
  }
 }
 private fun keys():JSONObject=JSONObject(keyFile.readFully().toString(Charsets.UTF_8))
 private fun encode(b:ByteArray)=android.util.Base64.encodeToString(b,android.util.Base64.NO_WRAP)
 private fun decode(s:String)=android.util.Base64.decode(s,android.util.Base64.NO_WRAP)
 fun open(dbKey:ByteArray):PrivateKey=synchronized(lock){
  root.mkdirs();queue.mkdirs()
  if(!keyFile.baseFile.exists()){
   check(queue.listFiles().orEmpty().none{it.extension in setOf("sms","env")}){"Inbox key missing"}
   val pair=KeyPairGenerator.getInstance("RSA").apply{initialize(2048)}.generateKeyPair()
   val privateBytes=pair.private.encoded
   val enc=try{encrypt(SecretKeySpec(dbKey,"AES"),privateBytes,"mali-inbox-private-v1")}finally{privateBytes.fill(0)}
   write(keyFile,JSONObject().put("public",encode(pair.public.encoded)).put("private",encode(enc)).put("generation",UUID.randomUUID().toString()).put("legacy",false).toString().toByteArray())
  }
  val current=keys()
  if(!current.has("generation")){current.put("generation",UUID.randomUUID().toString()).put("legacy",true);write(keyFile,current.toString().toByteArray())}
  val raw=decrypt(SecretKeySpec(dbKey,"AES"),decode(current.getString("private")),"mali-inbox-private-v1")
  try{KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(raw))}finally{raw.fill(0)}
 }
 fun configure(enabled:Boolean,senders:Set<String>,notifications:Map<String,NotificationApproval> = emptyMap()){synchronized(lock){
  require(senders.size<=1000)
  val apps=JSONObject();notifications.forEach{(pkg,approval)->apps.put(pkg,JSONObject().put("signer",approval.signer).put("approvedAt",approval.approvedAt))}
  val data=JSONObject().put("enabled",enabled).put("senders",JSONArray(senders.map(BankParser::sender))).put("notifications",apps).toString().toByteArray()
  try{write(config,encrypt(allowKey(true),data,"mali-inbox-allow-v1"))}finally{data.fill(0)}
 }}
 fun allowed():Set<String> =synchronized(lock){
  if(!config.baseFile.exists())return@synchronized emptySet()
  val data=decrypt(allowKey(false),config.readFully(),"mali-inbox-allow-v1")
  try{val j=JSONObject(data.toString(Charsets.UTF_8));if(!j.getBoolean("enabled"))emptySet()else j.getJSONArray("senders").let{a->(0 until a.length()).map{a.getString(it)}.toSet()}}finally{data.fill(0)}
 }
 private fun notificationApproval(pkg:String):NotificationApproval?=synchronized(lock){
  if(!config.baseFile.exists())return@synchronized null
  val bytes=decrypt(allowKey(false),config.readFully(),"mali-inbox-allow-v1")
  try{JSONObject(bytes.toString(Charsets.UTF_8)).optJSONObject("notifications")?.optJSONObject(pkg)?.let{NotificationApproval(it.getString("signer"),it.getLong("approvedAt"))}}finally{bytes.fill(0)}
 }
 fun allowsNotification(pkg:String,date:Long):Boolean=synchronized(lock){
  val approval=notificationApproval(pkg)?:return@synchronized false
  date>=approval.approvedAt&&BankNotificationSources.signerMatches(context,pkg,approval.signer)
 }
 fun captureNotification(pkg:String,date:Long,key:String,body:String):Boolean=synchronized(lock){
  if(!allowsNotification(pkg,date))return@synchronized false
  captureApproved(IncomingSms(BankNotificationSources.address(pkg),date,body,"NOTIFICATION",key))
 }
 fun capture(s:IncomingSms):Boolean=synchronized(lock){
  if(s.channel!="SMS"||BankParser.sender(s.sender) !in allowed())return@synchronized false
  captureApproved(s)
 }
 private fun captureApproved(s:IncomingSms):Boolean{
  if(s.date<0||!BankParser.eligible(s.body))return false
  check(queue.listFiles().orEmpty().count{it.extension in setOf("sms","env")}<10000){"Inbox full"}
  val publicKey=KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(decode(keys().getString("public"))))
  val secret=ByteArray(32).also(random::nextBytes)
  val id=UUID.randomUUID().toString()+if(s.channel=="NOTIFICATION")".env" else ".sms"
  val plain=JSONObject().put("sender",s.sender).put("date",s.date).put("body",s.body).put("channel",s.channel).put("deliveryKey",s.deliveryKey?:JSONObject.NULL).put("generation",keys().getString("generation")).toString().toByteArray()
  try{
   val wrap=Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding");wrap.init(Cipher.ENCRYPT_MODE,publicKey,oaep)
   val encrypted=encrypt(SecretKeySpec(secret,"AES"),plain,id)
   write(AtomicFile(File(queue,id)),wrap.doFinal(secret)+encrypted)
  }finally{secret.fill(0);plain.fill(0)}
  return true
 }
 fun pending():List<File> =synchronized(lock){queue.listFiles().orEmpty().filter{it.extension in setOf("sms","env")}.sortedBy{it.lastModified()}}
 fun read(file:File,key:PrivateKey):IncomingSms{
  require(file.parentFile==queue&&file.length() in 285..40000)
  val bytes=AtomicFile(file).readFully()
  val wrap=Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding");wrap.init(Cipher.DECRYPT_MODE,key,oaep)
  val secret=wrap.doFinal(bytes,0,256)
  val raw=try{decrypt(SecretKeySpec(secret,"AES"),bytes.copyOfRange(256,bytes.size),file.name)}finally{secret.fill(0)}
  return try{val j=JSONObject(raw.toString(Charsets.UTF_8));val current=keys();val gen=j.optString("generation","")
   if(gen!=current.getString("generation")&&!(gen.isEmpty()&&current.optBoolean("legacy",false)))throw StaleBankEnvelope()
   IncomingSms(j.getString("sender"),j.getLong("date"),j.getString("body"),j.optString("channel","SMS"),if(j.isNull("deliveryKey"))null else j.getString("deliveryKey"))}finally{raw.fill(0)}
 }
 fun beginReplacement(){synchronized(lock){
  check(pending().isEmpty()){"Process pending captured events before replacing vault"}
  configure(false,emptySet())
 }}
 fun rotateGeneration(){synchronized(lock){
  val current=keys();current.put("generation",UUID.randomUUID().toString()).put("legacy",false)
  write(keyFile,current.toString().toByteArray())
 }}
 fun wipe(){synchronized(lock){check(root.deleteRecursively()||!root.exists())}}
 fun acknowledge(file:File){synchronized(lock){require(file.parentFile==queue);check(file.delete()||!file.exists())}}
}
