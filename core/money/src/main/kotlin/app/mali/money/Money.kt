package app.mali.money
import java.math.BigDecimal
import java.math.RoundingMode
enum class Currency(val scale:Int,val symbol:String){ILS(2,"₪"),USD(2,"$"),JOD(3,"د.أ")}
data class Money(val currency:Currency,val minor:Long){
 operator fun plus(other:Money):Money {require(currency==other.currency);return copy(minor=Math.addExact(minor,other.minor))}
 operator fun unaryMinus()=copy(minor=Math.negateExact(minor))
 fun format():String=BigDecimal.valueOf(minor,currency.scale).toPlainString()+" "+currency.symbol
 companion object {
  fun parse(input:String,currency:Currency):Money{
   require(input.length<=80)
   val s=input.trim().map { c -> when(c){ in '٠'..'٩' -> '0'+(c-'٠');in '۰'..'۹' -> '0'+(c-'۰');'٫'->'.';'٬'->',';else->c} }.joinToString("")
   require(s.matches(Regex("[+-]?(?:[0-9]+|[0-9]{1,3}(?:,[0-9]{3})+)(?:\\.[0-9]+)?")))
   val d=BigDecimal(s.replace(",",""))
   return Money(currency,d.setScale(currency.scale,RoundingMode.UNNECESSARY).movePointRight(currency.scale).longValueExact())
  }
 }
}
