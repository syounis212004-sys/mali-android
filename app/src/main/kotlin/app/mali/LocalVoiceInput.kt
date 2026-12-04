package app.mali
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import app.mali.money.*
object VoiceDraft{
 /** Extract one explicit numeric amount only. Spoken words stay as an editable description. */
 fun parse(text:String,currency:Currency):Pair<String,String>?{
  val normalized=app.mali.sms.BankParser.normalize(text)
  val matches=Regex("(?<![0-9])[0-9]+(?:\\.[0-9]+)?(?![0-9])").findAll(normalized).toList()
  if(matches.size!=1)return null
  val match=matches.single()
  if(match.range.first>0&&normalized[match.range.first-1] in "-+−.,")return null
  if(match.range.last+1<normalized.length&&normalized[match.range.last+1] in ",.")return null
  val money=runCatching{Money.parse(match.value,currency)}.getOrNull()?.takeIf{it.minor>0}?:return null
  val title=normalized.removeRange(match.range).trim().take(150)
  return java.math.BigDecimal.valueOf(money.minor,currency.scale).toPlainString() to title
 }
}
@Composable fun LocalVoiceInput(vm:MaliViewModel,onText:(String)->Unit){
 val ctx=LocalContext.current
 val callback by rememberUpdatedState(onText)
 var listening by remember{mutableStateOf(false)}
 var recognizer by remember{mutableStateOf<SpeechRecognizer?>(null)}
 val available=remember{Build.VERSION.SDK_INT>=31&&runCatching{SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)}.getOrDefault(false)}
 fun stop(){recognizer?.destroy();recognizer=null;listening=false}
 fun start(){
  if(Build.VERSION.SDK_INT<31||!available||listening||vm.locked||vm.hidden)return
  try{
   val r=SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx);recognizer=r
   r.setRecognitionListener(object:RecognitionListener{
    override fun onReadyForSpeech(params:Bundle?){}
    override fun onBeginningOfSpeech(){}
    override fun onRmsChanged(rmsdB:Float){}
    override fun onBufferReceived(buffer:ByteArray?){}
    override fun onEndOfSpeech(){}
    override fun onPartialResults(partialResults:Bundle?){}
    override fun onEvent(eventType:Int,params:Bundle?){}
    override fun onError(error:Int){stop();vm.securityMessage("تعذر الإملاء المحلي؛ تحقق من نموذج اللغة أو اكتب يدويًا","Offline dictation unavailable; check the language model or type manually")}
    override fun onResults(results:Bundle?){
     val spoken=results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
     stop();if(!vm.locked&&!vm.hidden&&spoken!=null)callback(spoken.take(300))
    }
   })
   listening=true
   r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE,if(vm.arabic)"ar-PS"else"en-US").putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true).putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1))
  }catch(_:Exception){stop();vm.securityMessage("تعذر بدء الإملاء المحلي","Could not start offline dictation")}
 }
 val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->if(granted)start()}
 DisposableEffect(Unit){onDispose{recognizer?.cancel();recognizer?.destroy()}}
 if(available)TextButton(onClick={if(listening){recognizer?.cancel();stop()}else if(ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)start()else permission.launch(Manifest.permission.RECORD_AUDIO)},enabled=!vm.hidden&&!vm.busy){Text(if(listening)vm.t("إيقاف الإملاء","Stop dictation")else vm.t("إملاء صوتي محلي","Offline voice entry"))}
}
