package app.mali.sms
import java.util.Locale
import kotlin.math.*
data class CategoryExample(val text:String,val category:String)
data class CategorySuggestion(val category:String,val confidence:Double,val samples:Int)
object CategoryClassifier{
 private fun tokens(s:String)=Regex("[\\p{L}]{2,40}").findAll(BankParser.normalize(s).lowercase(Locale.ROOT)).map{it.value}.filter{it !in setOf("purchase","received","credited","debited","ils","usd","jod","nis","ref","balance","available","شيكل","دولار","دينار","الرصيد","المتاح","تم","خصم","لدى")}.take(80).toSet()
 /** Smoothed local Bernoulli-style token scoring; categorization only, never amount/direction. */
 fun suggest(text:String,examples:List<CategoryExample>):CategorySuggestion?{
  val valid=examples.filter{it.category.isNotBlank()}.takeLast(1000)
  val query=tokens(text);if(query.isEmpty()||valid.size<3)return null
  val grouped=valid.groupBy{it.category};if(grouped.size<2)return null
  val groups=grouped.mapValues{(_,v)->v.map{tokens(it.text)}}
  if(groups.values.flatten().none{it.intersect(query).isNotEmpty()})return null
  val scores=groups.mapValues{(_,rows)->ln((rows.size+1.0)/(valid.size+groups.size))+query.sumOf{token->ln((rows.count{token in it}+1.0)/(rows.size+2.0))}}
  val best=scores.maxByOrNull{it.value}?:return null
  val confidence=1.0/scores.values.sumOf{exp(it-best.value)}
  val support=groups.getValue(best.key).count{it.intersect(query).isNotEmpty()}
  return CategorySuggestion(best.key,confidence,support).takeIf{it.samples>=2&&it.confidence>=0.75}
 }
}
