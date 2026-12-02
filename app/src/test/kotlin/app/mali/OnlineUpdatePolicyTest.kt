package app.mali
import org.junit.Assert.*
import org.junit.Test
class OnlineUpdatePolicyTest{
 @Test fun onlyApprovedHttpsOrigins(){
  assertTrue(UpdatePolicy.allowedUrl("https://github.com/syounis212004-sys/mali-android/releases/latest/download/Mali-update.json"))
  assertTrue(UpdatePolicy.allowedUrl("https://release-assets.githubusercontent.com/github-production-release-asset/123?signature=test"))
  listOf("http://github.com/syounis212004-sys/mali-android/releases/latest/download/Mali-update.json","https://github.com/other/repo/releases/download/v1/a.apk","https://github.com.evil.test/a","https://github.com@evil.test/a","https://github.com:8443/syounis212004-sys/mali-android/releases/latest/download/Mali-update.json","https://github.com/syounis212004-sys/mali-android/releases/../../other","https://release-assets.githubusercontent.com.evil.test/a").forEach{assertFalse(it,UpdatePolicy.allowedUrl(it))}
 }
 @Test fun metadataIsBoundedAndVersioned(){
  val hash="ab".repeat(32)
  val valid=UpdatePolicy.release(5,"1.3.0",1024,hash)
  assertEquals("https://github.com/syounis212004-sys/mali-android/releases/download/v1.3.0/Mali-release.apk",valid.url)
  assertTrue(valid.isNewer(4));assertFalse(valid.isNewer(5))
  assertTrue(runCatching{UpdatePolicy.release(5,"../../other",1024,hash)}.isFailure)
  assertTrue(runCatching{UpdatePolicy.release(5,"1.3.0",0,hash)}.isFailure)
  assertTrue(runCatching{UpdatePolicy.release(5,"1.3.0",UpdatePolicy.MAX_APK+1,hash)}.isFailure)
  assertTrue(runCatching{UpdatePolicy.release(5,"1.3.0",1024,"bad")}.isFailure)
 }
 @Test fun bytesAndDigestMustMatch(){
  val release=UpdatePolicy.release(5,"1.3.0",3,"ab".repeat(32))
  UpdatePolicy.verifyDownload(release,3,"ab".repeat(32))
  assertTrue(runCatching{UpdatePolicy.verifyDownload(release,2,"ab".repeat(32))}.isFailure)
  assertTrue(runCatching{UpdatePolicy.verifyDownload(release,3,"cd".repeat(32))}.isFailure)
 }
}
