package app.mali
import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.*
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
@RunWith(AndroidJUnit4::class)
class MaliJourneyTest{
 @get:Rule val rule=createAndroidComposeRule<MainActivity>()
 @Test fun appWorksWithoutSmsOrNetwork(){
  val ctx=InstrumentationRegistry.getInstrumentation().targetContext
  val info=ctx.packageManager.getPackageInfo(ctx.packageName,PackageManager.GET_PERMISSIONS)
  val permissions=info.requestedPermissions.orEmpty().toSet()
  assertFalse("android.permission.INTERNET" in permissions);assertFalse("android.permission.ACCESS_NETWORK_STATE" in permissions);assertFalse("android.permission.READ_SMS" in permissions)
  rule.onNodeWithTag("pin").assertExists()
  rule.onNodeWithTag("pin").performTextInput("123456")
  if(rule.onAllNodesWithTag("confirmPin").fetchSemanticsNodes().isNotEmpty())rule.onNodeWithTag("confirmPin").performTextInput("123456")
  rule.onNodeWithTag("unlock").performClick()
  rule.waitUntil(30000){rule.onAllNodesWithTag("eye").fetchSemanticsNodes().isNotEmpty()}
  rule.onNodeWithTag("eye").assertExists()
 }
}
