package app.mali
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import java.security.MessageDigest
object BankNotificationSources{
 data class App(val pkg:String,val label:String)
 private fun digest(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
 fun address(pkg:String)="APP:"+digest(pkg.toByteArray(Charsets.UTF_8))
 fun apps(ctx:Context):List<App> = ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)
  .mapNotNull{r->val pkg=r.activityInfo?.packageName?:return@mapNotNull null;if(pkg==ctx.packageName)null else App(pkg,r.loadLabel(ctx.packageManager).toString())}.distinctBy{it.pkg}.sortedBy{it.label.lowercase()}
 private fun info(ctx:Context,pkg:String)=runCatching{ctx.packageManager.getPackageInfo(pkg,PackageManager.GET_SIGNING_CERTIFICATES).signingInfo}.getOrNull()
 fun signer(ctx:Context,pkg:String):String? = info(ctx,pkg)?.apkContentsSigners?.map{digest(it.toByteArray())}?.sorted()?.joinToString(",")?.takeIf{it.isNotBlank()}
 fun signerMatches(ctx:Context,pkg:String,expected:String):Boolean{
  val info=info(ctx,pkg)?:return false
  val current=info.apkContentsSigners.map{digest(it.toByteArray())}.sorted().joinToString(",")
  if(current==expected)return true
  return !info.hasMultipleSigners()&&',' !in expected&&info.signingCertificateHistory?.any{digest(it.toByteArray())==expected}==true
 }
}
