package app.mali
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.util.AtomicFile
import androidx.annotation.RequiresApi
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.security.MessageDigest

/** Optional, offline OCR. Only the two pinned official data blobs may be installed. */
object LocalDocuments{
 private const val MAX_TEXT=180000
 private const val MAX_FILE=40L*1024*1024
 private const val MAX_SIDE=2400
 private data class Model(val size:Int,val gitSha:String)
 private val models=mapOf("ara" to Model(1432056,"c8d129c67821c1592cac46836686b057ecc203dc"),"eng" to Model(4113088,"bbef4675053b5b468cdb477053e28b1c698ba08e"))
 private fun root(ctx:Context)=File(ctx.noBackupFilesDir,"ocr-models")
 fun modelReady(ctx:Context,lang:String):Boolean{
  val model=models[lang]?:return false
  val file=File(root(ctx),"tessdata/"+lang+".traineddata")
  return file.isFile&&file.length()==model.size.toLong()
 }
 fun install(ctx:Context,uri:Uri,lang:String){
  val model=models.getValue(lang);val dir=File(root(ctx),"tessdata");check(dir.mkdirs()||dir.isDirectory)
  val bytes=checkNotNull(ctx.contentResolver.openInputStream(uri)).use{input->
   val out=java.io.ByteArrayOutputStream();val buffer=ByteArray(8192)
   while(true){val n=input.read(buffer);if(n<0)break;require(out.size()+n<=model.size);out.write(buffer,0,n)}
   out.toByteArray()
  }
  require(verified(bytes,model)){"Unapproved language model"}
  val atomic=AtomicFile(File(dir,lang+".traineddata"));val stream=atomic.startWrite()
  try{stream.write(bytes);atomic.finishWrite(stream)}catch(e:Exception){atomic.failWrite(stream);throw e}
 }
 private fun verified(bytes:ByteArray,model:Model):Boolean{
  if(bytes.size!=model.size)return false
  val digest=MessageDigest.getInstance("SHA-1")
  digest.update(("blob "+bytes.size+"\u0000").toByteArray(Charsets.UTF_8));digest.update(bytes)
  return digest.digest().joinToString(""){"%02x".format(it)}==model.gitSha
 }
 private fun engine(ctx:Context,lang:String):TessBaseAPI{
  require(lang in models&&modelReady(ctx,lang)){"Install the language model first"}
  require(verified(File(root(ctx),"tessdata/"+lang+".traineddata").readBytes(),models.getValue(lang))){"Invalid local language model"}
  val api=TessBaseAPI()
  try{check(api.init(root(ctx).absolutePath,lang,TessBaseAPI.OEM_LSTM_ONLY));return api}catch(e:Exception){api.recycle();throw e}
 }
 private fun recognize(api:TessBaseAPI,bitmap:Bitmap):String{
  api.setImage(bitmap);return api.getUTF8Text().orEmpty().also{require(it.length<=MAX_TEXT){"OCR text exceeds the safe limit"}}
 }
 fun image(ctx:Context,uri:Uri,lang:String):String{
  val size=ctx.contentResolver.openAssetFileDescriptor(uri,"r")?.use{it.length}?:-1
  require(size in 1..MAX_FILE)
  val bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver,uri)){decoder,info,_->
   val w=info.size.width;val h=info.size.height;require(w in 1..40000&&h in 1..40000&&w.toLong()*h<=160000000L)
   val scale=minOf(1.0,MAX_SIDE.toDouble()/maxOf(w,h))
   decoder.setTargetSize(maxOf(1,(w*scale).toInt()),maxOf(1,(h*scale).toInt()));decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
  }
  try{val api=engine(ctx,lang);try{return recognize(api,bitmap)}finally{api.recycle()}}finally{bitmap.recycle()}
 }
 @RequiresApi(35)
 private fun pageText(page:PdfRenderer.Page)=page.textContents.joinToString("\n"){it.text}
 fun pdf(ctx:Context,uri:Uri,ocr:Boolean,lang:String):String{
  require(ocr||Build.VERSION.SDK_INT>=35){"Text PDF extraction requires Android 15 or OCR"}
  val fd=checkNotNull(ctx.contentResolver.openFileDescriptor(uri,"r"))
  fd.use{
   require(fd.statSize in 1..MAX_FILE)
   PdfRenderer(fd).use{pdf->
    require(pdf.pageCount in 1..(if(ocr)20 else 100)){"Split large PDFs before importing"}
    val api=if(ocr)engine(ctx,lang)else null
    try{
     val result=StringBuilder()
     for(i in 0 until pdf.pageCount){
      pdf.openPage(i).use{page->
       val text=if(api!=null){
        val scale=minOf(3.0,MAX_SIDE.toDouble()/maxOf(page.width,page.height))
        val bmp=Bitmap.createBitmap(maxOf(1,(page.width*scale).toInt()),maxOf(1,(page.height*scale).toInt()),Bitmap.Config.ARGB_8888)
        try{bmp.eraseColor(Color.WHITE);page.render(bmp,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);recognize(api,bmp)}finally{bmp.recycle()}
       }else if(Build.VERSION.SDK_INT>=35)pageText(page)else error("Unsupported Android")
       require(result.length+text.length+1<=MAX_TEXT);result.append(text).append('\n')
      }
     }
     return result.toString().trim()
    }finally{api?.recycle()}
   }
  }
 }
}
