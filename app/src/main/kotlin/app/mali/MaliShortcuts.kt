package app.mali
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.*
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.widget.RemoteViews
object MaliShortcuts{
 fun intent(ctx:Context,action:String)=Intent(ctx,MainActivity::class.java).setAction("app.mali."+action).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
 fun install(ctx:Context){
  val ar=ctx.getSharedPreferences("display",0).getBoolean("arabic",true)
  val entries=listOf(Triple("EXPENSE","مصروف","Expense"),Triple("INCOME","دخل","Income"),Triple("TRANSFER","تحويل","Transfer"),Triple("REVIEW","مراجعة","Review"))
  runCatching{ctx.getSystemService(ShortcutManager::class.java).dynamicShortcuts=entries.map{(action,a,e)->ShortcutInfo.Builder(ctx,action).setShortLabel(if(ar)a else e).setIcon(Icon.createWithResource(ctx,R.drawable.ic_mali)).setIntent(intent(ctx,action)).build()}}
 }
}
class MaliWidget:AppWidgetProvider(){
 override fun onUpdate(context:Context,manager:AppWidgetManager,ids:IntArray){
  val ar=context.getSharedPreferences("display",0).getBoolean("arabic",true)
  for(id in ids){
   val views=RemoteViews(context.packageName,R.layout.mali_widget)
   views.setTextViewText(R.id.widget_title,if(ar)"مالي • بيانات مخفية" else "Mali • amounts hidden")
   listOf(Triple(R.id.widget_expense,"EXPENSE",if(ar)"مصروف" else "Expense"),Triple(R.id.widget_budget,"BUDGET",if(ar)"الميزانية" else "Budget"),Triple(R.id.widget_review,"REVIEW",if(ar)"المراجعات" else "Reviews")).forEach{(view,action,label)->
    views.setTextViewText(view,label);views.setOnClickPendingIntent(view,PendingIntent.getActivity(context,view,MaliShortcuts.intent(context,action),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
   }
   manager.updateAppWidget(id,views)
  }
 }
}
