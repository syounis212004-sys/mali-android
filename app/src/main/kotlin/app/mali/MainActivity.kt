package app.mali
import android.os.Bundle
import android.os.Build
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
class MainActivity:ComponentActivity(){
 private lateinit var model:MaliViewModel
 private var pickingDocument=false
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState);enableEdgeToEdge()
  window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
  if(Build.VERSION.SDK_INT>=33)setRecentsScreenshotEnabled(false)
  model=ViewModelProvider(this)[MaliViewModel::class.java]
  setContent{MaliApp(model){pickingDocument=it}}
 }
 override fun onStop(){super.onStop();if(!pickingDocument&&::model.isInitialized)model.lock()}
}
