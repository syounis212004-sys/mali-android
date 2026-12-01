package app.mali
import app.mali.data.*
import org.json.JSONArray
import org.json.JSONObject
object BackupCodec{
 private fun array(items:List<JSONObject>)=JSONArray().apply{items.forEach{put(it)}}
 private fun objects(a:JSONArray,limit:Int):List<JSONObject>{require(a.length()<=limit);return (0 until a.length()).map{a.getJSONObject(it)}}
 fun encode(s:Snapshot):ByteArray=JSONObject().put("format",1)
  .put("accounts",array(s.accounts.map{JSONObject().put("id",it.id).put("name",it.name).put("currency",it.currency).put("type",it.type)}))
  .put("entries",array(s.entries.map{JSONObject().put("id",it.id).put("account",it.accountId).put("other",it.otherId?:JSONObject.NULL).put("kind",it.kind).put("currency",it.currency).put("minor",it.minor.toString()).put("title",it.title).put("category",it.category).put("date",it.date.toString()).put("source",it.source?:JSONObject.NULL)}))
  .put("budgets",array(s.budgets.map{JSONObject().put("id",it.id).put("category",it.category).put("currency",it.currency).put("minor",it.minor.toString())}))
  .put("rules",array(s.rules.map{JSONObject().put("id",it.id).put("label",it.label)})).toString().toByteArray(Charsets.UTF_8)
 private fun optional(o:JSONObject,k:String)=if(o.isNull(k))null else o.getString(k)
 fun decode(b:ByteArray):Snapshot{
  val root=JSONObject(b.toString(Charsets.UTF_8));require(root.getInt("format")==1)
  val s=Snapshot(objects(root.getJSONArray("accounts"),1000).map{Account(it.getString("id"),it.getString("name"),it.getString("currency"),it.getString("type"))},
   objects(root.getJSONArray("entries"),50000).map{Entry(it.getString("id"),it.getString("account"),optional(it,"other"),it.getString("kind"),it.getString("currency"),it.getString("minor").toLong(),it.getString("title"),it.getString("category"),it.getString("date").toLong(),optional(it,"source"))},
   objects(root.getJSONArray("budgets"),1000).map{Budget(it.getString("id"),it.getString("category"),it.getString("currency"),it.getString("minor").toLong())},
   objects(root.getJSONArray("rules"),1000).map{IgnoreRule(it.getString("id"),it.getString("label"))})
  JournalRepository.validateSnapshot(s);return s
 }
}
