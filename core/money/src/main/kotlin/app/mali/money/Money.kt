package app.mali.money
import java.math.BigDecimal
import java.math.RoundingMode
enum class Currency(val scale:Int,val symbol:String){
 ILS(2,"₪"),USD(2,"$"),JOD(3,"د.أ"),EUR(2,"€"),EGP(2,"EGP"),SAR(2,"SAR"),AED(2,"AED"),
 KWD(3,"KWD"),QAR(2,"QAR"),BHD(3,"BHD"),OMR(3,"OMR"),IQD(3,"IQD"),LBP(2,"LBP"),SYP(2,"SYP"),
 YER(2,"YER"),LYD(3,"LYD"),TND(3,"TND"),DZD(2,"DZD"),MAD(2,"MAD"),SDG(2,"SDG"),GBP(2,"£"),
 TRY(2,"TRY"),PKR(2,"PKR"),CNY(2,"CNY"),INR(2,"INR"),CAD(2,"CAD"),AUD(2,"AUD"),CHF(2,"CHF"),
 JPY(0,"JPY"),SEK(2,"SEK"),NOK(2,"NOK"),RUB(2,"RUB")
}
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
