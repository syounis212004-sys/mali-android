package app.mali
import android.content.Context
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import app.mali.data.ReceiptCrypto
object ReceiptImages{
 fun read(context:Context,uri:Uri):ByteArray{
  val resolver=context.contentResolver
  val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
  checkNotNull(resolver.openInputStream(uri)).use{BitmapFactory.decodeStream(it,null,bounds)}
  require(bounds.outWidth in 1..20000&&bounds.outHeight in 1..20000)
  var sample=1
  while(maxOf(bounds.outWidth,bounds.outHeight)/sample>1600)sample*=2
  val opts=BitmapFactory.Options().apply{inSampleSize=sample;inPreferredConfig=Bitmap.Config.ARGB_8888}
  val bitmap=checkNotNull(checkNotNull(resolver.openInputStream(uri)).use{BitmapFactory.decodeStream(it,null,opts)})
  try{
   for(quality in listOf(85,70,55,40)){
    val out=ByteArrayOutputStream();check(bitmap.compress(Bitmap.CompressFormat.JPEG,quality,out))
    if(out.size()<=ReceiptCrypto.maxImage)return out.toByteArray()
   }
   error("Image too large")
  }finally{bitmap.recycle()}
 }
}
