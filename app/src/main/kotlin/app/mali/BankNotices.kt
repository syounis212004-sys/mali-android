package app.mali
import android.app.*
import android.content.*
import androidx.core.app.NotificationCompat
object BankNotices{
 fun arrived(context:Context){if(context.getSharedPreferences("display",0).getBoolean("smsNotices",false))show(context,"bank_sms",301,"Bank messages","رسالة جديدة تنتظر المعالجة","New message awaits processing")}
 fun review(context:Context,count:Int){
  val prefs=context.getSharedPreferences("display",0)
  if(count<=0||!prefs.getBoolean("reviewNotices",true)){context.getSystemService(NotificationManager::class.java).cancel(302);return}
  show(context,"bank_review",302,"Bank reviews","توجد $count حركات تحتاج توضيحًا","$count transactions need clarification")
 }
 fun budget(context:Context)=show(context,"budget_warning",304,"Budget reminders","راجع ميزانيتك","Review your budget")
 fun debt(context:Context)=show(context,"debt_due",305,"Debt reminders","يوجد قسط مستحق للمراجعة","An installment is due for review")
 fun backup(context:Context)=show(context,"backup_reminder",303,"Backup reminders","تذكير بإنشاء نسخة احتياطية مشفرة","Reminder to create an encrypted backup")
 private fun show(context:Context,category:String,id:Int,name:String,arText:String,enText:String){
  val prefs=context.getSharedPreferences("display",0);val manager=context.getSystemService(NotificationManager::class.java)
  val public=prefs.getBoolean("publicNotices",false);val channelId=category+if(public)"_public" else "_secret"
  val channel=NotificationChannel(channelId,name,NotificationManager.IMPORTANCE_LOW)
  channel.lockscreenVisibility=if(public)Notification.VISIBILITY_PUBLIC else Notification.VISIBILITY_SECRET;manager.createNotificationChannel(channel)
  val intent=PendingIntent.getActivity(context,id,MaliShortcuts.intent(context,when(id){301,302->"REVIEW";304->"BUDGET";else->"HOME"}),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
  val ar=prefs.getBoolean("arabic",true)
  val shownText=if(id==302&&public){if(ar)"توجد مراجعات مالية" else "Financial reviews available"}else if(ar)arText else enText
  val n=NotificationCompat.Builder(context,channelId).setSmallIcon(app.mali.R.drawable.ic_mali).setContentTitle(if(ar)"مالي" else "Mali").setContentText(shownText).setContentIntent(intent).setAutoCancel(true).setOnlyAlertOnce(id==302).setVisibility(if(public)NotificationCompat.VISIBILITY_PUBLIC else NotificationCompat.VISIBILITY_SECRET).build()
  if(android.os.Build.VERSION.SDK_INT<33||context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==android.content.pm.PackageManager.PERMISSION_GRANTED)runCatching{manager.notify(id,n)}
 }
}
