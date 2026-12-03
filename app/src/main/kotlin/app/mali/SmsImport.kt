package app.mali
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.provider.Telephony
import app.mali.sms.BankParser
import java.time.LocalDate
object SmsImport{
 private val inbox=Telephony.Sms.Inbox.CONTENT_URI
 fun parseDate(text:String):LocalDate=LocalDate.parse(BankParser.normalize(text))
 fun canRead(context:Context)=context.checkSelfPermission(Manifest.permission.READ_SMS)==PackageManager.PERMISSION_GRANTED
 private fun requireRead(context:Context){if(!canRead(context))throw SecurityException("SMS permission")}
 fun senders(context:Context):List<String>{
  requireRead(context)
  val result=linkedMapOf<String,String>()
  val cursor=checkNotNull(try{context.contentResolver.query(inbox,arrayOf("address"),null,null,"date DESC")}catch(_:IllegalArgumentException){context.contentResolver.query(inbox,arrayOf("address"),null,null,null)}){"SMS provider unavailable"}
  cursor.use{c->
   while(c.moveToNext()&&result.size<500){c.getString(0)?.trim()?.takeIf{it.length in 1..100}?.let{result.putIfAbsent(BankParser.sender(it),it)}}
  }
  return result.values.toList()
 }
 data class Batch(val messages:List<IncomingSms>,val truncated:Boolean,val matched:Int,val skipped:Int,val manual:Boolean=false,val duplicates:Int=0)
 internal fun collect(c:Cursor,addresses:Set<String>,from:Long,endExclusive:Long,body:(Long)->String?):Batch{
  require(from<endExclusive)
  val approved=addresses.map(BankParser::sender).toSet()
  val result=mutableListOf<IncomingSms>()
  var matched=0;var skipped=0;var truncated=false
  while(c.moveToNext()){
   val sender=c.getString(1)?:continue
   val date=c.getLong(2)
   if(date<from||date>=endExclusive||BankParser.sender(sender) !in approved)continue
   if(matched>=5000){truncated=true;break}
   matched++
   val text=body(c.getLong(0))
   if(text==null||!BankParser.eligible(text)){skipped++;continue}
   result.add(IncomingSms(sender,c.getLong(3).takeIf{it>0}?:date,text))
  }
  return Batch(result.sortedBy{it.date},truncated,matched,skipped)
 }
 fun messages(context:Context,addresses:Set<String>,from:Long,endExclusive:Long):Batch{
  requireRead(context);require(addresses.isNotEmpty()&&addresses.size<=500&&from<endExclusive)
  val resolver=context.contentResolver
  val approved=addresses.map(BankParser::sender).toSet()
  val columns=arrayOf("_id","address","date","date_sent")
  val cursor=try{resolver.query(inbox,columns,"date >= ? AND date < ?",arrayOf(from.toString(),endExclusive.toString()),"date ASC")}
   catch(_:IllegalArgumentException){resolver.query(inbox,columns,null,null,null)}
   catch(_:android.database.sqlite.SQLiteException){resolver.query(inbox,columns,null,null,null)}
  return checkNotNull(cursor){"SMS provider unavailable"}.use{c->
   collect(c,addresses,from,endExclusive){id->
    checkNotNull(resolver.query(inbox,arrayOf("_id","address","date","body"),"_id = ?",arrayOf(id.toString()),null)){"SMS provider unavailable"}.use{row->
     if(row.moveToFirst()&&row.getLong(0)==id&&row.getString(1)?.let(BankParser::sender) in approved&&row.getLong(2)>=from&&row.getLong(2)<endExclusive)row.getString(3) else null
    }
   }
  }
 }
}
