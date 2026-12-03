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
 data class Batch(val messages:List<IncomingSms>,val truncated:Boolean,val matched:Int,val skipped:Int,val manual:Boolean=false,val duplicates:Int=0,val failed:Int=0)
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
 /** Read metadata first, then only approved bodies in bounded provider queries.
  * The legacy collect() helper remains for existing regression tests. */
 fun messages(context:Context,addresses:Set<String>,from:Long,endExclusive:Long,checkpoint:()->Unit={}):Batch{
  requireRead(context);require(addresses.isNotEmpty()&&addresses.size<=500&&from<endExclusive)
  val resolver=context.contentResolver
  val approved=addresses.map(BankParser::sender).toSet()
  val columns=arrayOf("_id","address","date","date_sent")
  val cursor=try{resolver.query(inbox,columns,"date >= ? AND date < ?",arrayOf(from.toString(),endExclusive.toString()),"date ASC, _id ASC")}
   catch(_:IllegalArgumentException){resolver.query(inbox,columns,null,null,null)}
   catch(_:android.database.sqlite.SQLiteException){resolver.query(inbox,columns,null,null,null)}
  data class Meta(val id:Long,val sender:String,val received:Long,val sent:Long)
  val result=mutableListOf<IncomingSms>();val page=ArrayList<Meta>(200)
  var matched=0;var skipped=0;var failed=0
  fun consume(){
   if(page.isEmpty())return
   checkpoint()
   val expected=page.associateBy{it.id}
   val seen=hashSetOf<Long>()
   fun readRows(c:Cursor){
    while(c.moveToNext()){
     checkpoint()
     val id=c.getLong(0);val m=expected[id]?:continue
     if(!seen.add(id))continue
     val sender=c.getString(1);val date=c.getLong(2)
     if(sender==null||BankParser.sender(sender)!=BankParser.sender(m.sender)||date!=m.received||date<from||date>=endExclusive){failed++;continue}
     val body=c.getString(3)
     if(body==null||!BankParser.eligible(body)){skipped++;continue}
     result.add(IncomingSms(m.sender,m.sent,body,deliveryKey=BankParser.eventId(m.sender,m.received,"provider:"+m.id)))
    }
   }
   try{
    val placeholders=page.joinToString(","){"?"}
    checkNotNull(resolver.query(inbox,arrayOf("_id","address","date","body"),"_id IN ("+placeholders+")",page.map{it.id.toString()}.toTypedArray(),null)){"SMS provider unavailable"}.use(::readRows)
   }catch(e:SecurityException){throw e}
   catch(e:java.util.concurrent.CancellationException){throw e}
   catch(e:Exception){
    // Some OEM SMS providers reject IN selections. Recover one approved row at a time.
    for(m in page.filter{it.id !in seen}){
     checkpoint()
     try{checkNotNull(resolver.query(inbox,arrayOf("_id","address","date","body"),"_id = ?",arrayOf(m.id.toString()),null)).use(::readRows)}
     catch(e:SecurityException){throw e}
     catch(e:java.util.concurrent.CancellationException){throw e}
     catch(_:Exception){if(seen.add(m.id))failed++}
    }
   }
   failed+=page.count{it.id !in seen};page.clear()
  }
  checkNotNull(cursor){"SMS provider unavailable"}.use{c->
   while(c.moveToNext()){
    checkpoint()
    val sender=c.getString(1)?:continue;val date=c.getLong(2)
    if(date<from||date>=endExclusive||BankParser.sender(sender) !in approved)continue
    matched++;page.add(Meta(c.getLong(0),sender,date,c.getLong(3).takeIf{it>0}?:date))
    if(page.size>=200)consume()
   }
   consume()
  }
  return Batch(result.sortedBy{it.date},false,matched,skipped,failed=failed)
 }
}
