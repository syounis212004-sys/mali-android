package app.mali
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.*
import java.util.zip.ZipInputStream

/** Read a selected sheet of a bounded XLSX without formula execution or extracting files. */
object LocalXlsx{
 private const val LIMIT=16*1024*1024
 private fun parser(bytes:ByteArray):XmlPullParser{
  val xml=bytes.toString(Charsets.UTF_8)
  require(!xml.contains("<!DOCTYPE")&&!xml.contains("<!ENTITY"))
  return Xml.newPullParser().apply{setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,true);setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);setInput(StringReader(xml))}
 }
 private fun attr(p:XmlPullParser,name:String):String?=(0 until p.attributeCount).firstOrNull{p.getAttributeName(it)==name}?.let{p.getAttributeValue(it)}
 private fun events(bytes:ByteArray,handle:(XmlPullParser)->Unit){
  val p=parser(bytes)
  while(p.eventType!=XmlPullParser.END_DOCUMENT){handle(p);p.next()}
 }
 fun table(input:InputStream,sheetIndex:Int=0):List<List<String>>{
  val files=mutableMapOf<String,ByteArray>();var total=0;var count=0
  ZipInputStream(input.buffered()).use{zip->
   while(true){
    val entry=zip.nextEntry?:break
    require(++count<=256)
    val name=entry.name
    require(name.length<=200&&!name.startsWith("/")&&!name.contains('\\')&&name.split('/').none{it==".."})
    if(!entry.isDirectory){
     val out=ByteArrayOutputStream();val buffer=ByteArray(8192)
     val wanted=name=="xl/workbook.xml"||name=="xl/_rels/workbook.xml.rels"||name=="xl/sharedStrings.xml"||name.startsWith("xl/worksheets/")&&name.endsWith(".xml")
     while(true){val n=zip.read(buffer);if(n<0)break;total+=n;require(total<=LIMIT);if(wanted)out.write(buffer,0,n)}
     if(wanted){require(!files.containsKey(name));files[name]=out.toByteArray()}
    }
    zip.closeEntry()
   }
  }
  val sheets=mutableListOf<String>()
  events(checkNotNull(files["xl/workbook.xml"])){p->if(p.eventType==XmlPullParser.START_TAG){
   if(p.name=="workbookPr")require(attr(p,"date1904") !in setOf("1","true")){"1904 date system is not supported"}
   if(p.name=="sheet")sheets.add(checkNotNull(attr(p,"id")))
  }}
  require(sheets.size in 1..32&&sheetIndex in sheets.indices){"Choose a valid worksheet number"}
  var target:String?=null
  events(checkNotNull(files["xl/_rels/workbook.xml.rels"])){p->if(p.eventType==XmlPullParser.START_TAG&&p.name=="Relationship"&&attr(p,"Id")==sheets[sheetIndex]){
   require(attr(p,"TargetMode")!="External"&&attr(p,"Type")?.endsWith("/worksheet")==true)
   val t=checkNotNull(attr(p,"Target"))
   require(!t.contains("..")&&!t.contains('\\'))
   require(target==null)
   target=if(t.startsWith("/"))t.removePrefix("/")else "xl/"+t
  }}
  val sheet=checkNotNull(target)
  require(sheet.startsWith("xl/worksheets/")&&sheet.endsWith(".xml"))
  val strings=mutableListOf<String>()
  files["xl/sharedStrings.xml"]?.let{bytes->
   var text:StringBuilder?=null
   events(bytes){p->
    if(p.eventType==XmlPullParser.START_TAG){when(p.name){"si"->text=StringBuilder();"t"->{val value=p.nextText();text?.append(value);require((text?.length?:0)<=4096)}}}
    else if(p.eventType==XmlPullParser.END_TAG&&p.name=="si"){require(strings.size<500000);strings.add(checkNotNull(text).toString());text=null}
   }
  }
  val rows=mutableListOf<List<String>>()
  var row:MutableList<String>?=null
  var col=-1;var type="";var value="";var inline:StringBuilder?=null;var inCell=false
  fun column(ref:String):Int{
   require(ref.matches(Regex("[A-Z]{1,3}[1-9][0-9]{0,6}")))
   val n=ref.takeWhile{it in 'A'..'Z'}.fold(0){a,c->a*26+(c-'A'+1)}-1
   require(n in 0..63);return n
  }
  events(checkNotNull(files[sheet])){p->
   when(p.eventType){
    XmlPullParser.START_TAG->when(p.name){
     "row"->{require(row==null);row=mutableListOf();col=-1}
     "c"->{require(row!=null&&!inCell);val next=column(checkNotNull(attr(p,"r")));require(next>col);col=next;type=attr(p,"t").orEmpty();value="";inline=StringBuilder();inCell=true}
     "f"->error("Formula cells are not accepted; export values")
     "v"->{if(inCell)value=p.nextText().also{require(it.length<=4096)}}
     "t"->{if(inCell&&type=="inlineStr"){inline?.append(p.nextText());require((inline?.length?:0)<=4096)}}
    }
    XmlPullParser.END_TAG->when(p.name){
     "c"->{require(inCell);val r=checkNotNull(row)
      val cell=when(type){"s"->strings[value.toInt()];"inlineStr"->inline.toString(); "","n","str","d"->value;else->error("Unsupported cell type")}
      while(r.size<=col)r.add("")
      r[col]=cell;inCell=false
     }
     "row"->{require(!inCell);val r=checkNotNull(row);if(r.any{it.isNotBlank()}){require(rows.size<50001);rows.add(r.toList())};row=null}
    }
   }
  }
  return rows
 }
}
