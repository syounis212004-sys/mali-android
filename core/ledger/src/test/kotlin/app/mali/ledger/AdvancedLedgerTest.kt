package app.mali.ledger
import app.mali.money.*
import org.junit.Test
import org.junit.Assert.*
class AdvancedLedgerTest{
 @Test fun refundReducesExpenseWithoutIncome(){val c=Currency.ILS;val expense=Journal.create("a","x",null,Kind.EXPENSE,Money(c,1000));val refund=Journal.create("b","x",null,Kind.REFUND,Money(c,250));assertEquals(750L,Ledger.total(Kind.EXPENSE,c,listOf(expense,refund)).minor);assertEquals(0L,Ledger.total(Kind.INCOME,c,listOf(expense,refund)).minor)}
 @Test fun fxLegsDoNotCountAsIncomeOrExpense(){val x=Journal.create("a","x",null,Kind.FX_OUT,Money(Currency.ILS,10000));val y=Journal.create("b","y",null,Kind.FX_IN,Money(Currency.USD,2500));assertEquals(-10000L,Ledger.balance("x",Currency.ILS,listOf(x,y)).minor);assertEquals(2500L,Ledger.balance("y",Currency.USD,listOf(x,y)).minor);assertEquals(0L,Ledger.total(Kind.EXPENSE,Currency.ILS,listOf(x,y)).minor)}
}
