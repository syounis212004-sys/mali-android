package app.mali
import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.provider.Telephony
import app.mali.sms.BankParser
import java.util.concurrent.*
class BankSmsReceiver:BroadcastReceiver(){
 companion object{
  private val worker=ThreadPoolExecutor(1,1,0L,TimeUnit.MILLISECONDS,ArrayBlockingQueue<Runnable>(128))
  private fun failed(ctx:Context){synchronized(worker){val p=ctx.getSharedPreferences("display",0);p.edit().putInt("smsCaptureFailures",(p.getInt("smsCaptureFailures",0)+1).coerceAtMost(1000000)).apply()}}
 }
 override fun onReceive(context:Context,intent:Intent){
  if(intent.action!=Telephony.Sms.Intents.SMS_RECEIVED_ACTION||context.checkSelfPermission(Manifest.permission.RECEIVE_SMS)!=PackageManager.PERMISSION_GRANTED)return
  val pending=goAsync();val app=context.applicationContext
  try{worker.execute{
   try{
    val parts=Telephony.Sms.Intents.getMessagesFromIntent(intent)
    if(parts.isNotEmpty()){
     val sender=parts.first().originatingAddress
     if(sender!=null&&parts.all{it.originatingAddress?.let(BankParser::sender)==BankParser.sender(sender)}){
      val inbox=BankInbox(app)
      if(inbox.capture(IncomingSms(sender,parts.first().timestampMillis,parts.joinToString(""){it.messageBody.orEmpty()}))){
       app.sendBroadcast(Intent("app.mali.INBOX_CHANGED").setPackage(app.packageName));BankNotices.arrived(app)
      }
     }
    }
   }catch(_:Exception){failed(app)}
   finally{pending.finish()}
  }}catch(_:RejectedExecutionException){failed(app);pending.finish()}
 }
}
