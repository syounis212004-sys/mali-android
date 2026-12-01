package app.mali
import android.os.Bundle
import android.os.Build
import android.view.WindowManager
import android.content.*
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.biometric.BiometricPrompt
import androidx.biometric.BiometricManager
import kotlinx.coroutines.*
import androidx.compose.runtime.SideEffect
class MainActivity:FragmentActivity(){
 private lateinit var model:MaliViewModel
 private var pickingDocument=false
 private var stoppedAt:Long?=null
 private var lockJob:Job?=null
 private var bioPrompt:BiometricPrompt?=null
 private val inboxChanged=object:BroadcastReceiver(){override fun onReceive(context:Context,intent:Intent){if(::model.isInitialized)model.syncSms()}}
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState);enableEdgeToEdge()
  window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
  if(Build.VERSION.SDK_INT>=33)setRecentsScreenshotEnabled(false)
  model=ViewModelProvider(this)[MaliViewModel::class.java];BackupReminder.ensure(this);model.requestShortcut(intent.action);MaliShortcuts.install(this)
  setContent{val allow=model.screenshotsAllowed&&!model.locked;SideEffect{applyPrivacy(allow)};MaliApp(model){pickingDocument=it}}
 }
 private fun applyPrivacy(allow:Boolean=model.screenshotsAllowed&&!model.locked){if(allow&&lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)else window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)}
 override fun onNewIntent(intent:Intent){super.onNewIntent(intent);setIntent(intent);model.requestShortcut(intent.action)}
 override fun onResume(){super.onResume();applyPrivacy()}
 override fun onPause(){window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);super.onPause()}
 override fun onStart(){
  super.onStart();ContextCompat.registerReceiver(this,inboxChanged,IntentFilter("app.mali.INBOX_CHANGED"),ContextCompat.RECEIVER_NOT_EXPORTED)
  lockJob?.cancel();val stopped=stoppedAt;stoppedAt=null
  if(stopped!=null&&SystemClock.elapsedRealtime()-stopped>=model.lockDelaySeconds*1000L)model.lock()
  model.syncSms()
 }
 override fun onStop(){
  unregisterReceiver(inboxChanged);super.onStop()
  if(!pickingDocument&&::model.isInitialized){
   stoppedAt=SystemClock.elapsedRealtime();lockJob?.cancel()
   if(model.lockDelaySeconds==0)model.lock()else lockJob=lifecycleScope.launch{delay(model.lockDelaySeconds*1000L);model.lock()}
  }
 }
 private fun promptInfo()=BiometricPrompt.PromptInfo.Builder().setTitle(model.t("فتح خزنة مالي","Mali vault")).setSubtitle(model.t("استخدم البصمة المحمية","Use strong biometrics")).setNegativeButtonText(model.t("استخدم الرمز","Use PIN")).setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG).build()
 private fun available()=BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)==BiometricManager.BIOMETRIC_SUCCESS
 fun enrollBiometric(pin:String){
  if(model.locked||!available()){model.securityMessage("البصمة القوية غير متاحة","Strong biometrics unavailable");return}
  lifecycleScope.launch{
   var raw:ByteArray?=null
   try{
    raw=withContext(Dispatchers.IO){val chars=pin.toCharArray();try{Vault(this@MainActivity).unlock(chars)}finally{chars.fill('\u0000')}}
    val secret=checkNotNull(raw);val vault=BiometricVault(this@MainActivity);val cipher=vault.prepareEnrollment()
    bioPrompt=BiometricPrompt(this@MainActivity,ContextCompat.getMainExecutor(this@MainActivity),object:BiometricPrompt.AuthenticationCallback(){
     override fun onAuthenticationError(errorCode:Int,errString:CharSequence){secret.fill(0);model.updateBiometricEnabled(vault.configured())}
     override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult){
      try{check(!model.locked);vault.finishEnrollment(checkNotNull(result.cryptoObject?.cipher),secret);model.updateBiometricEnabled(true)}catch(_:Exception){model.securityMessage("تعذر تفعيل البصمة","Could not enroll biometrics")}finally{secret.fill(0)}
     }
    })
    bioPrompt!!.authenticate(promptInfo(),BiometricPrompt.CryptoObject(cipher))
   }catch(e:CancellationException){raw?.fill(0);throw e}catch(_:Exception){raw?.fill(0);model.securityMessage("تعذر تفعيل البصمة؛ تحقق من الرمز","Could not enroll biometrics; check PIN")}
  }
 }
 fun unlockBiometric(){
  if(!model.locked||!available())return
  val vault=BiometricVault(this)
  try{
   val cipher=vault.prepareUnlock()
   bioPrompt=BiometricPrompt(this,ContextCompat.getMainExecutor(this),object:BiometricPrompt.AuthenticationCallback(){
    override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult){
     try{model.unlockBiometric(vault.finishUnlock(checkNotNull(result.cryptoObject?.cipher)))}catch(_:Exception){model.securityMessage("استخدم رمز الدخول","Use your PIN")}
    }
   })
   bioPrompt!!.authenticate(promptInfo(),BiometricPrompt.CryptoObject(cipher))
  }catch(_:Exception){model.securityMessage("تغيرت البصمة أو تعذر فتحها. استخدم الرمز.","Biometrics changed or unavailable. Use PIN.")}
 }
 fun disableBiometric(){runCatching{BiometricVault(this).disable()}.onSuccess{model.updateBiometricEnabled(false)}}
}
