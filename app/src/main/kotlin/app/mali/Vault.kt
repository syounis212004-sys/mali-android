package app.mali
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import app.mali.security.SealedFile
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
class Vault(private val context:Context,private val namespace:String=""){
 private val file=AtomicFile(File(context.noBackupFilesDir,"vault-v1"+namespace))
 private val recovery=AtomicFile(File(context.noBackupFilesDir,"vault-recovery-v1"+namespace))
 private val prefs=context.getSharedPreferences("vault-control"+namespace,Context.MODE_PRIVATE)
 private val alias="mali-vault-wrap-v1"+namespace
 fun configured()=file.baseFile.exists()
 private fun key(create:Boolean):SecretKey{
  val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
  (store.getKey(alias,null) as? SecretKey)?.let{return it}
  check(create){"Key unavailable"}
  return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").run{
   init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());generateKey()
  }
 }
 fun setup(pin:CharArray):ByteArray{
  require(!configured()&&(namespace.isNotBlank()||!context.getDatabasePath("mali.db").exists())&&validPin(pin))
  val dbKey=ByteArray(32).also(SecureRandom()::nextBytes)
  try{
   wrapPin(dbKey,pin)
   return dbKey
  }catch(e:Exception){dbKey.fill(0);throw e}
 }
 fun unlock(pin:CharArray):ByteArray{
  require(validPin(pin));check(configured())
  check(waitSeconds()==0L)
  try{
   val data=file.readFully();require(data.size in 61..512)
   val cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key(false),GCMParameterSpec(128,data.copyOfRange(0,12)))
   val inner=cipher.doFinal(data,12,data.size-12)
   val normalized=normalize(pin);val raw=try{SealedFile.decrypt(inner,normalized)}finally{inner.fill(0);normalized.fill('\u0000')}
   require(raw.size==32);prefs.edit().remove("fails").remove("until").commit();return raw
  }catch(e:Exception){
   val count=(prefs.getInt("fails",0)+1).coerceAtMost(20)
   val seconds=if(count<3)0L else (5L shl (count-3).coerceAtMost(6)).coerceAtMost(300)
   prefs.edit().putInt("fails",count).putLong("until",System.currentTimeMillis()+seconds*1000).commit()
   throw e
  }
 }
 private fun wrapPin(raw:ByteArray,pin:CharArray){
  require(validPin(pin)&&raw.size==32)
  val normalized=normalize(pin);val sealed=try{SealedFile.encrypt(raw,normalized)}finally{normalized.fill('\u0000')}
  try{
   val cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key(true))
   val data=cipher.iv+cipher.doFinal(sealed)
   val out=file.startWrite()
   try{out.write(data);file.finishWrite(out)}catch(e:Exception){file.failWrite(out);throw e}
  }finally{sealed.fill(0)}
 }
 fun createRecovery(pin:CharArray):String{
  val raw=unlock(pin)
  val random=ByteArray(32).also(SecureRandom()::nextBytes)
  val token=android.util.Base64.encodeToString(random,android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING)
  random.fill(0);val chars=token.toCharArray()
  try{
   val sealed=SealedFile.encrypt(raw,chars);val out=recovery.startWrite()
   try{out.write(sealed);recovery.finishWrite(out)}catch(e:Exception){recovery.failWrite(out);throw e}
   return token
  }finally{raw.fill(0);chars.fill('\u0000')}
 }
 fun recover(token:String,newPin:CharArray):ByteArray{
  require(configured()&&recovery.baseFile.exists()&&token.matches(Regex("[A-Za-z0-9_-]{43}"))&&validPin(newPin))
  val chars=token.toCharArray()
  val raw=try{SealedFile.decrypt(recovery.readFully(),chars)}finally{chars.fill('\u0000')}
  try{require(raw.size==32);wrapPin(raw,newPin);prefs.edit().clear().commit();return raw}catch(e:Exception){raw.fill(0);throw e}
 }
 fun hasRecovery()=recovery.baseFile.exists()
 fun destroy(){
  val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
  store.deleteEntry(alias);file.delete();recovery.delete();prefs.edit().clear().commit()
 }
 fun waitSeconds()=((prefs.getLong("until",0)-System.currentTimeMillis()).coerceIn(0,300000)+999)/1000
 private fun normalize(pin:CharArray)=CharArray(pin.size){i->when(val c=pin[i]){in '٠'..'٩'->'0'+(c-'٠');in '۰'..'۹'->'0'+(c-'۰');else->c}}
 private fun validPin(pin:CharArray)=pin.size in 6..12&&pin.all{it in '0'..'9'||it in '٠'..'٩'||it in '۰'..'۹'}
}
