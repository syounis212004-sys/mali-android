package app.mali
import java.net.URI
object UpdatePolicy {
 const val ROOT="https://github.com/syounis212004-sys/mali-android/releases/"
 const val MANIFEST=ROOT+"latest/download/Mali-update.json"
 const val TEMPLATE_PACK=ROOT+"download/mali-templates/Mali-templates.json"
 const val MAX_APK=150L*1024*1024
 private const val PATH="/syounis212004-sys/mali-android/releases/"
 private val versionPattern=Regex("[0-9]{1,4}\\.[0-9]{1,4}\\.[0-9]{1,4}")
 data class Release internal constructor(val code:Long,val version:String,val bytes:Long,val sha256:String){
  val url get()=ROOT+"download/v"+version+"/Mali-release.apk"
  fun isNewer(installed:Long)=code>installed
 }
 fun release(code:Long,version:String,bytes:Long,hash:String):Release{
  require(code in 1..Int.MAX_VALUE.toLong()&&versionPattern.matches(version)&&bytes in 1..MAX_APK&&Regex("[0-9a-f]{64}").matches(hash))
  return Release(code,version,bytes,hash)
 }
 fun allowedUrl(raw:String):Boolean=runCatching{
  val u=URI(raw)
  if(u.scheme!="https"||u.userInfo!=null||u.fragment!=null||u.port !in listOf(-1,443))return@runCatching false
  when(u.host){
   "github.com"->u.rawQuery==null&&u.rawPath==u.path&&u.normalize().path==u.path&&
    (u.path==PATH+"latest/download/Mali-update.json"||u.path==PATH+"download/mali-templates/Mali-templates.json"||Regex(PATH+"download/v[0-9]{1,4}\\.[0-9]{1,4}\\.[0-9]{1,4}/Mali-(?:update\\.json|release\\.apk)").matches(u.path))
   "release-assets.githubusercontent.com","objects.githubusercontent.com","github-releases.githubusercontent.com"->!u.path.isNullOrBlank()
   else->false
  }
 }.getOrDefault(false)
 fun verifyDownload(release:Release,bytes:Long,hash:String){require(bytes==release.bytes&&hash==release.sha256){"APK integrity mismatch"}}
}
