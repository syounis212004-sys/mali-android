package app.mali
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.*
import android.os.SystemClock
object BackupReminder{
 private fun intent(context:Context,flags:Int)=PendingIntent.getBroadcast(context,411,Intent(context,BackupReminderReceiver::class.java),PendingIntent.FLAG_IMMUTABLE or flags)
 fun schedule(context:Context,days:Int){
  val alarm=context.getSystemService(AlarmManager::class.java)
  if(days<=0){intent(context,PendingIntent.FLAG_NO_CREATE)?.let{alarm.cancel(it);it.cancel()};return}
  val interval=days.toLong()*86400000L
  val pi=checkNotNull(intent(context,PendingIntent.FLAG_UPDATE_CURRENT))
  alarm.setInexactRepeating(AlarmManager.ELAPSED_REALTIME_WAKEUP,SystemClock.elapsedRealtime()+interval,interval,pi)
 }
 fun ensure(context:Context){val days=context.getSharedPreferences("display",0).getInt("backupReminderDays",0);if(days>0&&intent(context,PendingIntent.FLAG_NO_CREATE)==null)schedule(context,days)}
}
class BackupReminderReceiver:BroadcastReceiver(){override fun onReceive(context:Context,intent:Intent){if(context.getSharedPreferences("display",0).getInt("backupReminderDays",0)>0)BankNotices.backup(context)}}
class BackupBootReceiver:BroadcastReceiver(){override fun onReceive(context:Context,intent:Intent){if(intent.action==Intent.ACTION_BOOT_COMPLETED)BackupReminder.schedule(context,context.getSharedPreferences("display",0).getInt("backupReminderDays",0))}}
