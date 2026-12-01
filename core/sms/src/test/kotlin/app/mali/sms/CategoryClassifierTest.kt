package app.mali.sms
import org.junit.Test
import org.junit.Assert.*
class CategoryClassifierTest{
 @Test fun learnsFromLocalCategoryExamples(){
  val data=listOf(CategoryExample("Purchase supermarket grocery","Food"),CategoryExample("Purchase supermarket grocery","Food"),CategoryExample("Purchase fuel petrol station","Transport"),CategoryExample("Purchase fuel station","Transport"))
  val s=CategoryClassifier.suggest("Purchase supermarket grocery",data)
  assertEquals("Food",s?.category);assertTrue((s?.confidence?:0.0)>=0.75)
  assertNull(CategoryClassifier.suggest("unseen merchant",data));assertNull(CategoryClassifier.suggest("supermarket",data.take(1)))
 }
}
