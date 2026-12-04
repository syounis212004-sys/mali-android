package app.mali
import android.content.Context
import android.content.pm.PackageManager
import android.util.AtomicFile
import app.mali.sms.BankParser
import app.mali.sms.BankResult
import org.json.JSONObject
import java.io.File
import java.security.PublicKey
import java.security.Signature
import java.security.cert.CertificateFactory
import java.util.Base64
import java.util.Locale

data class LiteralBankRule(val sender:String,val prefix:String,val kind:String){
 init{
  require(sender.length in 1..100&&sender==BankParser.sender(sender))
  require(prefix.length in 4..100&&prefix==prefix.trim()&&prefix.none{it.isDigit()||it.isISOControl()})
  require(!BankParser.sensitive(prefix)&&!BankParser.isExceptional(prefix))
  require(kind in setOf("DEBIT","CREDIT","TRANSFER_IN","TRANSFER_OUT"))
 }
}
data class TemplatePack(val version:Long,val rules:List<LiteralBankRule>)
object BankParsing{
 @Volatile private var installed=TemplatePack(0,emptyList())
 val version get()=installed.version
 fun activate(pack:TemplatePack){installed=pack}
 fun parse(sender:String,body:String):BankResult=parseWith(installed,sender,body)
 fun parseWith(pack:TemplatePack,sender:String,body:String):BankResult{
  val original=BankParser.parse(body)
  // The signed literal may clarify direction only, never change an amount, fee or successful built-in parse.
  if(original !is BankResult.Review||original.reason!="direction"||BankParser.sensitive(body)||BankParser.isExceptional(body))return original
  val normalized=BankParser.normalize(body)
  val rule=pack.rules.filter{r->
   r.sender==BankParser.sender(sender)&&normalized.startsWith(r.prefix,ignoreCase=true)&&
    (normalized.length==r.prefix.length||normalized[r.prefix.length].isWhitespace()||normalized[r.prefix.length] in ":،;,.")
  }.singleOrNull()?:return original
  val direction=when(rule.kind){"DEBIT"->"Purchase";"CREDIT"->"Received";"TRANSFER_IN"->"Incoming transfer";else->"Outgoing transfer"}
  val result=BankParser.parse(direction+" "+body)
  return (result as? BankResult.Candidate)?.takeIf{!it.refund&&it.income==(rule.kind in setOf("CREDIT","TRANSFER_IN"))&&it.transfer==rule.kind.startsWith("TRANSFER_")}?:original
 }
}
object TemplatePacks{
 const val MAX_BYTES=256*1024
 private val DOMAIN="MALI-TEMPLATES-V1\u0000".toByteArray(Charsets.UTF_8)
 private fun file(ctx:Context)=AtomicFile(File(ctx.noBackupFilesDir,"signed-bank-templates.json"))
 private fun prefs(ctx:Context)=ctx.getSharedPreferences("template-pack-state",Context.MODE_PRIVATE)
 @Suppress("DEPRECATION")
 private fun publicKey(ctx:Context):PublicKey{
  val info=ctx.packageManager.getPackageInfo(ctx.packageName,PackageManager.GET_SIGNING_CERTIFICATES)
  val signer=checkNotNull(info.signingInfo).apkContentsSigners.single()
  return CertificateFactory.getInstance("X.509").generateCertificate(signer.toByteArray().inputStream()).publicKey
 }
 fun verify(bytes:ByteArray,key:PublicKey):TemplatePack{
  require(bytes.size in 1..MAX_BYTES)
  val envelope=JSONObject(bytes.toString(Charsets.UTF_8))
  require(envelope.getInt("schema")==1)
  val decoder=Base64.getDecoder()
  val payload=decoder.decode(envelope.getString("payload"));val sig=decoder.decode(envelope.getString("signature"))
  require(payload.size in 1..160000&&sig.size in 1..8192)
  val alg=when(key.algorithm.uppercase(Locale.ROOT)){"RSA"->"SHA256withRSA";"EC"->"SHA256withECDSA";else->error("Unsupported signing key")}
  require(Signature.getInstance(alg).run{initVerify(key);update(DOMAIN);update(payload);verify(sig)}){"Invalid template signature"}
  val json=JSONObject(payload.toString(Charsets.UTF_8))
  require(json.getInt("schema")==1)
  val version=json.getLong("version");require(version>0)
  val array=json.getJSONArray("rules");require(array.length()<=1000)
  val rules=(0 until array.length()).map{i->val r=array.getJSONObject(i);LiteralBankRule(BankParser.sender(r.getString("sender")),r.getString("prefix"),r.getString("kind"))}
  require(rules.map{it.sender to it.prefix.lowercase(Locale.ROOT)}.distinct().size==rules.size)
  return TemplatePack(version,rules)
 }
 fun load(ctx:Context):TemplatePack{
  val state=prefs(ctx)
  if(!state.getBoolean("enabled",true)||!file(ctx).baseFile.isFile)return TemplatePack(0,emptyList())
  val raw=file(ctx).readFully();val pack=verify(raw,publicKey(ctx))
  require(pack.version>=state.getLong("highest",0)){"Template rollback"}
  return pack
 }
 @Synchronized fun install(ctx:Context,bytes:ByteArray):TemplatePack{
  val p=verify(bytes,publicKey(ctx));val state=prefs(ctx)
  val saved=file(ctx).takeIf{it.baseFile.isFile}?.let{runCatching{it.readFully()}.getOrNull()}
  val savedVersion=saved?.let{runCatching{verify(it,publicKey(ctx)).version}.getOrDefault(0L)}?:0L
  val floor=maxOf(state.getLong("highest",0),savedVersion)
  require(p.version>floor||p.version==floor&&!state.getBoolean("enabled",true)&&saved!=null&&java.security.MessageDigest.isEqual(bytes,saved)){"Template version is not newer"}
  val target=file(ctx);val out=target.startWrite()
  try{out.write(bytes);target.finishWrite(out)}catch(e:Exception){target.failWrite(out);throw e}
  check(state.edit().putLong("highest",p.version).putBoolean("enabled",true).commit())
  return p
 }
 fun builtInsOnly(ctx:Context){check(prefs(ctx).edit().putBoolean("enabled",false).commit())}
}
