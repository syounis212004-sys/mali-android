package app.mali.money
import org.junit.Test
import org.junit.Assert.*
class MoneyTest {
 @Test fun ilsExactAddition(){assertEquals(3030L,(Money.parse("10.10",Currency.ILS)+Money.parse("20.20",Currency.ILS)).minor)}
 @Test fun jodThreeDigits(){assertEquals(1234L,Money.parse("١٫٢٣٤",Currency.JOD).minor)}
 @Test(expected=ArithmeticException::class) fun rejectExtraDecimals(){Money.parse("1.001",Currency.ILS)}
 @Test(expected=IllegalArgumentException::class) fun rejectCrossCurrencySum(){Money(Currency.ILS,1)+Money(Currency.USD,1)}
 @Test(expected=ArithmeticException::class) fun rejectOverflow(){Money(Currency.ILS,Long.MAX_VALUE)+Money(Currency.ILS,1)}
 @Test fun arabicGrouping(){assertEquals(125050L,Money.parse("١٬٢٥٠٫٥٠",Currency.ILS).minor)}
 @Test(expected=IllegalArgumentException::class) fun malformedGrouping(){Money.parse("1,2",Currency.ILS)}
}
