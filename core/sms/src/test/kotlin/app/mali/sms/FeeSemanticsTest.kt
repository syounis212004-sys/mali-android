package app.mali.sms
import org.junit.Test
import org.junit.Assert.*
class FeeSemanticsTest{
 @Test fun separateDebit(){assertEquals(FeeMode.SEPARATE,FeeSemantics.infer(10000,2000,100,7900,false))}
 @Test fun includedDebit(){assertEquals(FeeMode.INCLUDED,FeeSemantics.infer(10000,2000,100,8000,false));assertEquals(1900L,FeeSemantics.principal(2000,100,false,FeeMode.INCLUDED))}
 @Test fun incomingNet(){assertEquals(FeeMode.INCLUDED,FeeSemantics.infer(10000,2000,100,12000,true));assertEquals(2100L,FeeSemantics.principal(2000,100,true,FeeMode.INCLUDED))}
 @Test fun mismatchAndOverflow(){assertNull(FeeSemantics.infer(10000,2000,100,500,false));assertNull(FeeSemantics.infer(Long.MAX_VALUE,100,10,0,true))}
}
