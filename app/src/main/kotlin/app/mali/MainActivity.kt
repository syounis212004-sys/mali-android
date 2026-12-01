package app.mali
import android.os.Bundle
import android.content.*
import androidx.core.content.ContextCompat
import android.os.Build
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
class MainActivity:ComponentActivity(){
 private lateinit var model:MaliViewModel
 private var pickingDocument=false
 private val inboxChanged=object:BroadcastReceiver(){override fun onReceive(context:Context,intent:Intent){if(::model.isInitialized)model.syncSms()}}
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState);enableEdgeToEdge()
  window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
  if(Build.VERSION.SDK_INT>=33)setRecentsScreenshotEnabled(false)
  model=ViewModelProvider(this)[MaliViewModel::class.java]
  setContent{MaliApp(model){pickingDocument=it}}
 }
 override fun onStart(){super.onStart();ContextCompat.registerReceiver(this,inboxChanged,IntentFilter("app.mali.INBOX_CHANGED"),ContextCompat.RECEIVER_NOT_EXPORTED);model.syncSms()}
 override fun onStop(){unregisterReceiver(inboxChanged);super.onStop();if(!pickingDocument&&::model.isInitialized)model.lock()}
}
