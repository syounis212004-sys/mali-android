package app.mali
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
object SmsImport{
 fun senders(context:Context):List<String>{
  check(context.checkSelfPermission(Manifest.permission.READ_SMS)==PackageManager.PERMISSION_GRANTED)
  val result=linkedSetOf<String>()
  context.contentResolver.query(Telephony.Sms.Inbox.CONTENT_URI,arrayOf("address"),null,null,"date DESC")?.use{c->
   while(c.moveToNext()&&result.size<500){c.getString(0)?.takeIf{it.length in 1..100}?.let(result::add)}
  }
  return result.toList()
 }
 data class Batch(val messages:List<IncomingSms>,val truncated:Boolean)
 fun messages(context:Context,addresses:Set<String>,from:Long):Batch{
  check(context.checkSelfPermission(Manifest.permission.READ_SMS)==PackageManager.PERMISSION_GRANTED)
  if(addresses.isEmpty())return Batch(emptyList(),false)
  require(addresses.size<=500)
  val result=mutableListOf<IncomingSms>()
  val args=(listOf(from.toString())+addresses.toList()).toTypedArray()
  val selection="date>=? AND address COLLATE NOCASE IN ("+addresses.joinToString(","){"?"}+")"
  var truncated=false
  context.contentResolver.query(Telephony.Sms.Inbox.CONTENT_URI,arrayOf("address","date_sent","date","body"),selection,args,"date ASC")?.use{c->
   while(c.moveToNext()){
    val sender=c.getString(0)?:continue
    val body=c.getString(3)?:continue
    if(body.length !in 1..4096||app.mali.sms.BankParser.sensitive(body))continue
    if(result.size==5000){truncated=true;break}
    result.add(IncomingSms(sender,c.getLong(1).takeIf{it>0}?:c.getLong(2),body))
   }
  }
  return Batch(result,truncated)
 }
}
