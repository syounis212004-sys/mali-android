package app.mali
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.security.MessageDigest
object LocalUpdate{
 private fun certificates(info:android.content.pm.PackageInfo):Set<String> = checkNotNull(info.signingInfo).apkContentsSigners.map{MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).joinToString(""){b->"%02x".format(b)}}.toSet()
 fun verifyIdentity(packageName:String,installedName:String,version:Long,installedVersion:Long,signers:Set<String>,installedSigners:Set<String>){
  require(packageName==installedName&&version>installedVersion&&signers.isNotEmpty()&&signers==installedSigners){"APK identity, version or signature mismatch"}
 }
 fun verifyFile(context:Context,file:File,expectedCode:Long?=null){
  val pm=context.packageManager
  val candidate=checkNotNull(pm.getPackageArchiveInfo(file.absolutePath,PackageManager.GET_SIGNING_CERTIFICATES))
  val installed=pm.getPackageInfo(context.packageName,PackageManager.GET_SIGNING_CERTIFICATES)
  verifyIdentity(candidate.packageName,installed.packageName,candidate.longVersionCode,installed.longVersionCode,certificates(candidate),certificates(installed))
  if(expectedCode!=null)require(candidate.longVersionCode==expectedCode)
 }
 fun prepare(context:Context,uri:Uri):File{
  val dir=File(context.cacheDir,"local-update").apply{mkdirs()}
  dir.listFiles()?.filter{it.name.startsWith("Mali-update")}?.forEach{it.delete()}
  val file=File(dir,"Mali-update.apk")
  try{
   checkNotNull(context.contentResolver.openInputStream(uri)).use{input->file.outputStream().use{output->
    val buffer=ByteArray(65536);var total=0L
    while(true){val n=input.read(buffer);if(n<0)break;total+=n;require(total<=150L*1024*1024);output.write(buffer,0,n)}
   }}
   verifyFile(context,file)
   return file
  }catch(e:Exception){file.delete();throw e}
 }
 fun install(context:Context,file:File){
  require(file.parentFile==File(context.cacheDir,"local-update")&&file.isFile)
  val uri=FileProvider.getUriForFile(context,context.packageName+".updates",file)
  context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
 }
}
