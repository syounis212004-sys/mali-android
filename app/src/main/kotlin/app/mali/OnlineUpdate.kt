package app.mali
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URI
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
/** Fixed public update source. No financial data, credentials or identifiers. */
object OnlineUpdate {
 private suspend fun <T> read(url:String,block:suspend (HttpsURLConnection)->T):T{
  var next=url
  repeat(6){
   currentCoroutineContext().ensureActive()
   require(UpdatePolicy.allowedUrl(next)){"Unapproved update origin"}
   val conn=URI(next).toURL().openConnection() as HttpsURLConnection
   try{
    conn.instanceFollowRedirects=false;conn.requestMethod="GET"
    conn.connectTimeout=15000;conn.readTimeout=20000;conn.useCaches=false
    conn.setRequestProperty("Accept-Encoding","identity");conn.setRequestProperty("User-Agent","Mali-Update")
    when(val status=conn.responseCode){
     200->return block(conn)
     301,302,303,307,308->{val location=conn.getHeaderField("Location")?:throw IOException("Missing redirect");next=URI(next).resolve(location).toString()}
     else->throw IOException("Update HTTP "+status)
    }
   }finally{conn.disconnect()}
  }
  throw IOException("Too many redirects")
 }
 suspend fun templatePack():ByteArray=withContext(Dispatchers.IO){
  read(UpdatePolicy.TEMPLATE_PACK){conn->
   val out=java.io.ByteArrayOutputStream()
   conn.inputStream.use{input->val buffer=ByteArray(4096);while(true){currentCoroutineContext().ensureActive();val n=input.read(buffer);if(n<0)break;require(out.size()+n<=TemplatePacks.MAX_BYTES);out.write(buffer,0,n)}}
   out.toByteArray()
  }
 }
 suspend fun check():UpdatePolicy.Release=withContext(Dispatchers.IO){
  read(UpdatePolicy.MANIFEST){conn->
   val out=java.io.ByteArrayOutputStream()
   conn.inputStream.use{input->
    val buffer=ByteArray(4096)
    while(true){currentCoroutineContext().ensureActive();val n=input.read(buffer);if(n<0)break;require(out.size()+n<=16384);out.write(buffer,0,n)}
   }
   val j=JSONObject(out.toString("UTF-8"))
   require(j.getInt("schema")==1&&j.getString("package")=="app.mali")
   UpdatePolicy.release(j.getLong("versionCode"),j.getString("versionName"),j.getLong("size"),j.getString("sha256"))
  }
 }
 suspend fun download(release:UpdatePolicy.Release,destination:File,onProgress:suspend (Long)->Unit)=withContext(Dispatchers.IO){
  var total=0L;var notified=0L
  val digest=MessageDigest.getInstance("SHA-256")
  read(release.url){conn->
   val length=conn.contentLengthLong
   require(length<0||length==release.bytes)
   conn.inputStream.use{input->destination.outputStream().use{output->
    val buffer=ByteArray(64*1024)
    while(true){
     currentCoroutineContext().ensureActive()
     val n=input.read(buffer);if(n<0)break
     total+=n;require(total<=release.bytes&&total<=UpdatePolicy.MAX_APK)
     output.write(buffer,0,n);digest.update(buffer,0,n)
     if(total-notified>=256*1024||total==release.bytes){notified=total;onProgress(total)}
    }
   }}
  }
  UpdatePolicy.verifyDownload(release,total,digest.digest().joinToString(""){"%02x".format(it)})
 }
}
