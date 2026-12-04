package app.mali
import app.mali.money.*
import java.math.BigDecimal
import java.math.RoundingMode
/** Exact decimal arithmetic with normal precedence; division must be exact at currency scale. */
object QuickAmount{
 fun evaluate(input:String,currency:Currency):Money{
  require(input.length in 1..80)
  val s=input.map{c->when(c){in '٠'..'٩'->'0'+(c-'٠');in '۰'..'۹'->'0'+(c-'۰');'٫'->'.';'−'->'-';'×'->'*';'÷'->'/';else->c}}.joinToString("").replace(" ","")
  if(s.none{it in "+-*/"})return Money.parse(s,currency)
  require(s.matches(Regex("[0-9]+(?:\\.[0-9]+)?(?:[+*/-][0-9]+(?:\\.[0-9]+)?){1,15}")))
  val parts=Regex("[0-9]+(?:\\.[0-9]+)?|[+*/-]").findAll(s).map{it.value}.toList()
  var sum=BigDecimal.ZERO;var sign=1;var term=BigDecimal(parts.first())
  for(i in 1 until parts.size step 2){
   val n=BigDecimal(parts[i+1]);when(parts[i]){
    "*"->term=term.multiply(n)
    "/"->term=term.divide(n,currency.scale,RoundingMode.UNNECESSARY)
    else->{sum=sum.add(if(sign==1)term else term.negate());sign=if(parts[i]=="+")1 else -1;term=n}
   }
   require(term.precision()<=80)
  }
  val total=sum.add(if(sign==1)term else term.negate())
  require(total.signum()>0)
  return Money.parse(total.stripTrailingZeros().toPlainString(),currency)
 }
}
