package app.mali.security
import org.junit.Assert.*
import org.junit.Test
class BackupTest {
 @Test fun roundTrip(){val input="synthetic finance data".toByteArray();val encrypted=SealedFile.encrypt(input,"password123".toCharArray());assertArrayEquals(input,SealedFile.decrypt(encrypted,"password123".toCharArray()));assertFalse(encrypted.decodeToString().contains("synthetic finance"))}
 @Test fun wrongPasswordNoMutation(){val e=SealedFile.encrypt(byteArrayOf(1,2),"password123".toCharArray());assertTrue(runCatching{SealedFile.decrypt(e,"badpassword".toCharArray())}.isFailure)}
 @Test fun tamperNoMutation(){val e=SealedFile.encrypt(byteArrayOf(1,2),"password123".toCharArray());e[e.lastIndex]=(e.last().toInt() xor 1).toByte();assertTrue(runCatching{SealedFile.decrypt(e,"password123".toCharArray())}.isFailure)}
 @Test fun rejectTruncated(){assertTrue(runCatching{SealedFile.decrypt(byteArrayOf(1),"password123".toCharArray())}.isFailure)}
}
