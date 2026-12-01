package app.mali
import android.app.*
import android.content.*
import androidx.core.app.NotificationCompat
object BankNotices{
 fun arrived(context:Context){
  val prefs=context.getSharedPreferences("display",0)
  if(!prefs.getBoolean("smsNotices",false)&&!prefs.getBoolean("reviewNotices",false))return
  val manager=context.getSystemService(NotificationManager::class.java)
  val channel=NotificationChannel("bank_sms","Bank messages",NotificationManager.IMPORTANCE_LOW)
  channel.lockscreenVisibility=Notification.VISIBILITY_SECRET;manager.createNotificationChannel(channel)
  val intent=PendingIntent.getActivity(context,0,Intent(context,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
  val ar=prefs.getBoolean("arabic",true)
  val n=NotificationCompat.Builder(context,"bank_sms").setSmallIcon(app.mali.R.drawable.ic_mali).setContentTitle(if(ar)"مالي" else "Mali").setContentText(if(ar)"رسالة جديدة تنتظر المعالجة" else "New message awaits processing").setContentIntent(intent).setAutoCancel(true).setVisibility(if(prefs.getBoolean("publicNotices",false))NotificationCompat.VISIBILITY_PUBLIC else NotificationCompat.VISIBILITY_SECRET).build()
  runCatching{manager.notify(301,n)}
 }
}
