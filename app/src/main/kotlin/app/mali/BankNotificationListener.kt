package app.mali
import android.app.Notification
import android.content.Intent
import android.os.Process
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.mali.sms.BankParser
import java.util.concurrent.*
class BankNotificationListener:NotificationListenerService(){
 companion object{
  private val worker=ThreadPoolExecutor(1,1,0L,TimeUnit.MILLISECONDS,ArrayBlockingQueue<Runnable>(128))
 }
 private fun failure(){val p=getSharedPreferences("display",0);synchronized(worker){p.edit().putInt("notificationCaptureFailures",(p.getInt("notificationCaptureFailures",0)+1).coerceAtMost(1000000)).apply()}}
 override fun onListenerConnected(){super.onListenerConnected();runCatching{activeNotifications?.forEach{enqueue(it)}}}
 override fun onNotificationPosted(sbn:StatusBarNotification){enqueue(sbn)}
 private fun enqueue(sbn:StatusBarNotification){
  if(sbn.packageName==packageName||sbn.user!=Process.myUserHandle())return
  try{worker.execute{
   try{
    val inbox=BankInbox(applicationContext)
    if(!inbox.allowsNotification(sbn.packageName,sbn.postTime))return@execute
    val x=sbn.notification.extras
    val texts=(listOf(x.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),x.getCharSequence(Notification.EXTRA_TEXT)?.toString(),x.getCharSequence(Notification.EXTRA_TITLE)?.toString())+
     x.getCharSequenceArray(Notification.EXTRA_TEXT_LINES).orEmpty().map{it.toString()}).filterNotNull().filter{it.isNotBlank()}.distinct()
    val body=NotificationFinancialText.select(texts)?:return@execute
    val delivery=BankParser.eventId(sbn.packageName,sbn.postTime,sbn.key+"\u0000"+body)
    if(inbox.captureNotification(sbn.packageName,sbn.postTime,delivery,body)){
     sendBroadcast(Intent("app.mali.INBOX_CHANGED").setPackage(packageName));BankNotices.arrived(applicationContext)
    }
   }catch(_:Exception){failure()}
  }}catch(_:RejectedExecutionException){failure()}
 }
}
