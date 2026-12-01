package app.mali.security
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
object SealedFile {
 private val magic=byteArrayOf(77,65,76,73,1)
 private const val rounds=210000
 const val maxPlain=8*1024*1024
 private fun key(password:CharArray,salt:ByteArray):SecretKeySpec {
  val spec=PBEKeySpec(password,salt,rounds,256)
  val raw=try{SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded}finally{spec.clearPassword()}
  return try{SecretKeySpec(raw,"AES")}finally{raw.fill(0)}
 }
 fun encrypt(plain:ByteArray,password:CharArray):ByteArray{
  require(password.size in 6..128 && plain.size<=maxPlain)
  val random=SecureRandom();val salt=ByteArray(16).also(random::nextBytes);val iv=ByteArray(12).also(random::nextBytes)
  val cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key(password,salt),GCMParameterSpec(128,iv));cipher.updateAAD(magic)
  return magic+salt+iv+cipher.doFinal(plain)
 }
 fun decrypt(blob:ByteArray,password:CharArray):ByteArray{
  require(password.size in 6..128&&blob.size in 49..(maxPlain+49)&&blob.copyOfRange(0,5).contentEquals(magic))
  val salt=blob.copyOfRange(5,21);val iv=blob.copyOfRange(21,33)
  val cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key(password,salt),GCMParameterSpec(128,iv));cipher.updateAAD(magic)
  return cipher.doFinal(blob,33,blob.size-33)
 }
}
