package app.mali
import org.json.JSONObject
import app.mali.ledger.*
import app.mali.money.*

/** Untrusted, explicitly imported structured data; never executes suggestions or posts directly. */
object StructuredStatement {
 const val MAX_CHARS=180000
 val headers=listOf("date","currency","amount","reference","balance","description")
 val mapping=mapOf("date" to "1","currency" to "2","signed" to "3","reference" to "4","balance" to "5","description" to "6")
 fun table(raw:String,currency:Currency):List<List<String>>{
  require(raw.length in 1..MAX_CHARS)
  val j=JSONObject(raw)
  require(j.keys().asSequence().toSet()==setOf("schema","rows")&&j.getString("schema")=="MALI_STATEMENT_V1")
  val rows=j.getJSONArray("rows");require(rows.length() in 1..3000)
  val result=List(rows.length()){i->
   val r=rows.getJSONObject(i)
   val keys=r.keys().asSequence().toSet()
   require(keys.containsAll(setOf("date","currency","amount"))&&keys.all{it in headers})
   fun field(name:String,required:Boolean=false):String{
    if(!r.has(name)||r.isNull(name)){require(!required);return ""}
    return (r.get(name) as? String?:error("Fields must be strings")).also{require(it.length<=150&&it.none{c->c.isISOControl()})}
   }
   val code=field("currency",true);require(code==currency.name)
   val amount=field("amount",true);require(amount.matches(Regex("[+-]?[0-9]+(?:\\.[0-9]+)?")))
   val balance=field("balance");require(balance.isEmpty()||balance.matches(Regex("[+-]?[0-9]+(?:\\.[0-9]+)?")))
   listOf(field("date",true),code,amount,field("reference"),balance,field("description"))
  }
  return (listOf(headers)+result).also{StatementCsv.decode(it,StatementColumns(0,1,signedAmount=2,reference=3,balance=4,description=5),currency)}
 }
}
