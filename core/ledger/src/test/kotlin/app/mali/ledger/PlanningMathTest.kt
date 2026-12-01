package app.mali.ledger
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
class PlanningMathTest {
 @Test fun shortMonthAndBoundary(){
  assertEquals(LocalDate.of(2027,2,28),PlanningMath.period(LocalDate.of(2027,3,1),31).start)
  assertEquals(LocalDate.of(2027,3,31),PlanningMath.period(LocalDate.of(2027,3,1),31).endExclusive)
 }
 @Test fun installmentsPreserveMinorUnits(){
  assertEquals(listOf(334L,333L,333L),PlanningMath.installments(1000,3))
 }
 @Test fun datesKeepOriginalAnchor(){
  assertEquals(listOf("2027-01-31","2027-02-28","2027-03-31"),PlanningMath.dates(LocalDate.of(2027,1,31),3).map{it.toString()})
 }
 @Test fun carryDoesNotCreateNegativeLimit(){
  assertEquals(0L,PlanningMath.carry(100,150,false))
  assertEquals(50L,PlanningMath.carry(100,50,true))
 }
}
