package app.mali
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
class BiometricVault(private val context:Context){
 private val alias="mali-biometric-v1"
 private val file=AtomicFile(File(context.noBackupFilesDir,"vault-biometric-v1"))
 private fun store()=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
 fun configured()=file.baseFile.exists()&&runCatching{store().containsAlias(alias)}.getOrDefault(false)
 @Suppress("DEPRECATION")
 fun prepareEnrollment():Cipher{
  disable()
  val generator=KeyGenerator.getInstance("AES","AndroidKeyStore")
  generator.init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
   .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256)
   .setUserAuthenticationRequired(true).setUserAuthenticationValidityDurationSeconds(-1).setInvalidatedByBiometricEnrollment(true).build())
  return Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.ENCRYPT_MODE,generator.generateKey())}
 }
 fun finishEnrollment(cipher:Cipher,raw:ByteArray){
  require(raw.size==32);val blob=cipher.iv+cipher.doFinal(raw)
  val out=file.startWrite();try{out.write(blob);file.finishWrite(out)}catch(e:Exception){file.failWrite(out);throw e}
 }
 fun prepareUnlock():Cipher{
  val blob=file.readFully();require(blob.size==60)
  val key=store().getKey(alias,null) as SecretKey
  return Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,blob.copyOfRange(0,12)))}
 }
 fun finishUnlock(cipher:Cipher):ByteArray{val blob=file.readFully();require(blob.size==60);return cipher.doFinal(blob,12,blob.size-12).also{require(it.size==32)}}
 fun disable(){store().deleteEntry(alias);file.delete()}
}
