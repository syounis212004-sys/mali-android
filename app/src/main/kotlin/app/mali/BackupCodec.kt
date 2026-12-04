package app.mali
import app.mali.data.*
import org.json.JSONArray
import org.json.JSONObject
object BackupCodec{
 private fun array(items:List<JSONObject>)=JSONArray().apply{items.forEach{put(it)}}
 private fun objects(a:JSONArray,limit:Int):List<JSONObject>{require(a.length()<=limit);return (0 until a.length()).map{a.getJSONObject(it)}}
 fun encode(s:Snapshot,settings:JSONObject=JSONObject()):ByteArray=JSONObject().put("format",5).put("settings",settings)
  .put("accounts",array(s.accounts.map{JSONObject().put("id",it.id).put("name",it.name).put("currency",it.currency).put("type",it.type).put("startAt",it.startAt.toString())}))
  .put("entries",array(s.entries.map{EntryJson.encode(it)}))
  .put("budgets",array(s.budgets.map{JSONObject().put("id",it.id).put("category",it.category).put("currency",it.currency).put("minor",it.minor.toString())}))
  .put("rules",array(s.rules.map{JSONObject().put("id",it.id).put("label",it.label)}))
  .put("senders",array(s.senders.map{JSONObject().put("id",it.id).put("address",it.address).put("account",it.accountId?:JSONObject.NULL).put("suffix",it.suffix?:JSONObject.NULL).put("auto",it.auto).put("channel",it.channel).put("package",it.packageName?:JSONObject.NULL).put("signer",it.signerSha256?:JSONObject.NULL).put("approvedAt",it.approvedAt).put("enabled",it.enabled)}))
  .put("sms",array(s.sms.map{JSONObject().put("id",it.id).put("sender",it.sender).put("body",it.body?.takeUnless(app.mali.sms.BankParser::sensitive)?:JSONObject.NULL).put("received",it.received.toString()).put("status",it.status).put("reason",it.reason).put("entry",it.entryId?:JSONObject.NULL).put("reference",it.referenceKey?:JSONObject.NULL).put("channel",it.channel).put("deliveryKey",it.deliveryKey?:JSONObject.NULL).put("bodyHmac",it.bodyHmac?:JSONObject.NULL).put("hmacKeyId",it.hmacKeyId?:JSONObject.NULL).put("patternKey",it.patternKey?:JSONObject.NULL).put("merchantKey",it.merchantKey?:JSONObject.NULL)}))
  .put("dedupKeys",array(s.dedupKeys.map{JSONObject().put("id",it.id).put("secret",it.secret)}))
  .put("templates",array(s.templates.map{JSONObject().put("id",it.id).put("sender",it.sender).put("category",it.category).put("auto",it.auto).put("blocked",it.blocked).put("feeMode",it.feeMode?:JSONObject.NULL)}))
  .put("categories",array(s.categories.map{JSONObject().put("id",it.id).put("name",it.name).put("parent",it.parentId?:JSONObject.NULL).put("color",it.color)}))
  .put("rates",array(s.rates.map{JSONObject().put("id",it.id).put("base",it.base).put("counter",it.counter).put("day",it.day).put("rate",it.rate)}))
  .put("quick",array(s.quick.map{JSONObject().put("id",it.id).put("name",it.name).put("account",it.accountId).put("kind",it.kind).put("minor",it.minor.toString()).put("category",it.category)}))
  .put("splits",array(s.splits.map{JSONObject().put("id",it.id).put("entry",it.entryId).put("category",it.category).put("minor",it.minor.toString())}))
  .put("revisions",array(s.revisions.map{JSONObject().put("id",it.id).put("entry",it.entryId).put("previous",it.previous).put("date",it.date.toString()).put("action",it.action)}))
  .put("plans",array(s.plans.map{JSONObject().put("id",it.id).put("title",it.title).put("kind",it.kind).put("account",it.accountId).put("other",it.otherId?:JSONObject.NULL).put("minor",it.minor.toString()).put("due",it.due).put("category",it.category).put("allocated",it.allocated.toString())}))
  .put("planPayments",array(s.planPayments.map{JSONObject().put("id",it.id).put("plan",it.planId).put("entry",it.entryId)}))
  .put("budgetPolicies",array(s.budgetPolicies.map{JSONObject().put("id",it.id).put("day",it.startDay).put("rollover",it.rollover).put("warning",it.warning).put("effective",it.effective)}))
  .put("receipts",array(s.receipts.map{JSONObject().put("id",it.id).put("entry",it.entryId).put("key",it.key).put("encrypted",it.encrypted)})).toString().toByteArray(Charsets.UTF_8)
 fun settings(b:ByteArray):JSONObject=JSONObject(b.toString(Charsets.UTF_8)).optJSONObject("settings")?:JSONObject()
 private fun optional(o:JSONObject,k:String)=if(o.isNull(k))null else o.getString(k)
 fun decode(b:ByteArray):Snapshot{
  val root=JSONObject(b.toString(Charsets.UTF_8));require(root.getInt("format") in 1..5)
  val s=Snapshot(objects(root.getJSONArray("accounts"),1000).map{Account(it.getString("id"),it.getString("name"),it.getString("currency"),it.getString("type"),if(root.getInt("format")>=5)it.getString("startAt").toLong()else 0L)},
   objects(root.getJSONArray("entries"),50000).map{EntryJson.decode(it)},
   objects(root.getJSONArray("budgets"),1000).map{Budget(it.getString("id"),it.getString("category"),it.getString("currency"),it.getString("minor").toLong())},
   objects(root.getJSONArray("rules"),1000).map{IgnoreRule(it.getString("id"),it.getString("label"))},
   objects(root.optJSONArray("senders")?:JSONArray(),1000).map{BankSender(it.getString("id"),it.getString("address"),optional(it,"account"),optional(it,"suffix"),it.getBoolean("auto"),it.optString("channel","SMS"),optional(it,"package"),optional(it,"signer"),it.optLong("approvedAt",0),it.optBoolean("enabled",true))},
   objects(root.optJSONArray("sms")?:JSONArray(),50000).map{
    val body=optional(it,"body");val sensitive=body?.let(app.mali.sms.BankParser::sensitive)==true
    val status=it.getString("status");val discard=sensitive&&status=="REVIEW"
    BankEvent(it.getString("id"),it.getString("sender"),if(sensitive)null else body,it.getString("received").toLong(),if(discard)"IGNORED" else status,if(discard)"redacted sensitive" else it.getString("reason"),optional(it,"entry"),optional(it,"reference"),it.optString("channel","SMS"),optional(it,"deliveryKey"),if(sensitive)null else optional(it,"bodyHmac"),if(sensitive)null else optional(it,"hmacKeyId"),if(sensitive)null else optional(it,"patternKey"),if(sensitive)null else optional(it,"merchantKey"))
   },
   objects(root.optJSONArray("templates")?:JSONArray(),10000).map{BankTemplate(it.getString("id"),it.getString("sender"),it.getString("category"),it.getBoolean("auto"),it.optBoolean("blocked",false),optional(it,"feeMode"))},
   objects(root.optJSONArray("categories")?:JSONArray(),5000).map{FinanceCategory(it.getString("id"),it.getString("name"),optional(it,"parent"),it.optString("color",""))},
   objects(root.optJSONArray("rates")?:JSONArray(),10000).map{FxQuote(it.getString("id"),it.getString("base"),it.getString("counter"),it.getString("day"),it.getString("rate"))},
   objects(root.optJSONArray("quick")?:JSONArray(),1000).map{QuickEntry(it.getString("id"),it.getString("name"),it.getString("account"),it.getString("kind"),it.getString("minor").toLong(),it.getString("category"))},
   objects(root.optJSONArray("splits")?:JSONArray(),100000).map{ExpenseSplit(it.getString("id"),it.getString("entry"),it.getString("category"),it.getString("minor").toLong())},
   objects(root.optJSONArray("revisions")?:JSONArray(),100000).map{EntryRevision(it.getString("id"),it.getString("entry"),it.getString("previous"),it.getString("date").toLong(),it.getString("action"))},
   objects(root.optJSONArray("plans")?:JSONArray(),10000).map{PlanItem(it.getString("id"),it.getString("title"),it.getString("kind"),it.getString("account"),optional(it,"other"),it.getString("minor").toLong(),it.getString("due"),it.getString("category"),it.getString("allocated").toLong())},
   objects(root.optJSONArray("planPayments")?:JSONArray(),50000).map{PlanPayment(it.getString("id"),it.getString("plan"),it.getString("entry"))},
   objects(root.optJSONArray("budgetPolicies")?:JSONArray(),1000).map{BudgetPolicy(it.getString("id"),it.getInt("day"),it.getBoolean("rollover"),it.getInt("warning"),it.getString("effective"))},
   objects(root.optJSONArray("receipts")?:JSONArray(),100).map{Receipt(it.getString("id"),it.getString("entry"),it.getString("key"),it.getString("encrypted"))},
   objects(root.optJSONArray("dedupKeys")?:JSONArray(),128).map{DedupKey(it.getString("id"),it.getString("secret"))})
  require(s.sms.none{it.body?.let(app.mali.sms.BankParser::sensitive)==true})
  JournalRepository.validateSnapshot(s);return s
 }
}
