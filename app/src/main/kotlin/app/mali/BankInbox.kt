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
data class IncomingSms(val sender:String,val date:Long,val body:String)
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
  if(!keyFile.baseFile.exists()){
   check(queue.listFiles().orEmpty().none{it.extension=="sms"}){"Inbox key missing"}
   val pair=KeyPairGenerator.getInstance("RSA").apply{initialize(2048)}.generateKeyPair()
   val privateBytes=pair.private.encoded
   val enc=try{encrypt(SecretKeySpec(dbKey,"AES"),privateBytes,"mali-inbox-private-v1")}finally{privateBytes.fill(0)}
   write(keyFile,JSONObject().put("public",encode(pair.public.encoded)).put("private",encode(enc)).toString().toByteArray())
  }
  val raw=decrypt(SecretKeySpec(dbKey,"AES"),decode(keys().getString("private")),"mali-inbox-private-v1")
  try{KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(raw))}finally{raw.fill(0)}
 }
 fun configure(enabled:Boolean,senders:Set<String>){synchronized(lock){
  require(senders.size<=1000)
  val data=JSONObject().put("enabled",enabled).put("senders",JSONArray(senders.map(BankParser::sender))).toString().toByteArray()
  try{write(config,encrypt(allowKey(true),data,"mali-inbox-allow-v1"))}finally{data.fill(0)}
 }}
 fun allowed():Set<String> =synchronized(lock){
  if(!config.baseFile.exists())return@synchronized emptySet()
  val data=decrypt(allowKey(false),config.readFully(),"mali-inbox-allow-v1")
  try{val j=JSONObject(data.toString(Charsets.UTF_8));if(!j.getBoolean("enabled"))emptySet()else j.getJSONArray("senders").let{a->(0 until a.length()).map{a.getString(it)}.toSet()}}finally{data.fill(0)}
 }
 fun capture(s:IncomingSms):Boolean=synchronized(lock){
  if(BankParser.sender(s.sender) !in allowed()||s.body.length !in 1..4096||s.date<0||BankParser.sensitive(s.body))return@synchronized false
  check(queue.listFiles().orEmpty().count{it.extension=="sms"}<10000){"Inbox full"}
  val publicKey=KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(decode(keys().getString("public"))))
  val secret=ByteArray(32).also(random::nextBytes)
  val id=UUID.randomUUID().toString()+".sms"
  val plain=JSONObject().put("sender",s.sender).put("date",s.date).put("body",s.body).toString().toByteArray()
  try{
   val wrap=Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding");wrap.init(Cipher.ENCRYPT_MODE,publicKey,oaep)
   val encrypted=encrypt(SecretKeySpec(secret,"AES"),plain,id)
   write(AtomicFile(File(queue,id)),wrap.doFinal(secret)+encrypted)
  }finally{secret.fill(0);plain.fill(0)}
  true
 }
 fun pending():List<File> =synchronized(lock){queue.listFiles().orEmpty().filter{it.extension=="sms"}.sortedBy{it.lastModified()}}
 fun read(file:File,key:PrivateKey):IncomingSms{
  require(file.parentFile==queue&&file.length() in 285..40000)
  val bytes=AtomicFile(file).readFully()
  val wrap=Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding");wrap.init(Cipher.DECRYPT_MODE,key,oaep)
  val secret=wrap.doFinal(bytes,0,256)
  val raw=try{decrypt(SecretKeySpec(secret,"AES"),bytes.copyOfRange(256,bytes.size),file.name)}finally{secret.fill(0)}
  return try{val j=JSONObject(raw.toString(Charsets.UTF_8));IncomingSms(j.getString("sender"),j.getLong("date"),j.getString("body"))}finally{raw.fill(0)}
 }
 fun acknowledge(file:File){synchronized(lock){require(file.parentFile==queue);check(file.delete()||!file.exists())}}
}
