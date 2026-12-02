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
  assertTrue("android.permission.INTERNET" in permissions);assertFalse("android.permission.ACCESS_NETWORK_STATE" in permissions);assertTrue("android.permission.READ_SMS" in permissions);assertTrue("android.permission.RECEIVE_SMS" in permissions);assertEquals(PackageManager.PERMISSION_DENIED,ctx.checkSelfPermission("android.permission.READ_SMS"));assertEquals(PackageManager.PERMISSION_DENIED,ctx.checkSelfPermission("android.permission.RECEIVE_SMS"))
  if(rule.onAllNodesWithTag("skipOnboarding").fetchSemanticsNodes().isNotEmpty())rule.onNodeWithTag("skipOnboarding").performClick()
  rule.onNodeWithTag("pin").assertExists()
  rule.onNodeWithTag("pin").performTextInput("123456")
  if(rule.onAllNodesWithTag("confirmPin").fetchSemanticsNodes().isNotEmpty())rule.onNodeWithTag("confirmPin").performTextInput("123456")
  rule.onNodeWithTag("unlock").performClick()
  rule.waitUntil(30000){rule.onAllNodesWithTag("eye").fetchSemanticsNodes().isNotEmpty()}
  rule.onNodeWithTag("eye").assertExists()
  // Network permission is only for user-requested updates; this journey runs without contacting the update source.
  rule.onNodeWithTag("nav-MORE").performClick()
  rule.onNodeWithTag("onlineUpdates").performScrollTo().performClick()
  rule.onNodeWithTag("checkUpdate").assertExists().assertIsEnabled()
  rule.onNodeWithTag("navBack").performClick()
  rule.onNodeWithTag("nav-MORE").assertIsSelected()
  rule.onNodeWithTag("nav-HOME").performClick()
  // Suggested senders must not grant SMS permissions or create approved mappings on selection.
  rule.onNodeWithText("المزيد").performClick()
  rule.onNodeWithTag("bankSms").performScrollTo().performClick()
  rule.onNodeWithTag("bankSection-IMPORT").assertIsSelected()
  rule.onNodeWithTag("bankList").performScrollToNode(hasTestTag("previewImport"))
  rule.onNodeWithTag("previewImport").assertIsNotEnabled()
  rule.onNodeWithTag("bankSection-SETUP").assertIsDisplayed().performClick()
  rule.onNodeWithTag("bankSection-SETUP").assertIsSelected()
  rule.onNodeWithTag("bankList").performScrollToNode(hasTestTag("senderPreset-BOP"))
  rule.onNodeWithTag("senderPreset-BOP").assertIsDisplayed().assertIsEnabled().performClick()
  rule.onNodeWithTag("senderAddress").assertTextContains("BOP")
  rule.onNodeWithTag("senderAuto").assertIsOff()
  rule.onNodeWithText("إلغاء").performClick()
  rule.onNodeWithTag("senderAddress").assertDoesNotExist()
  rule.onNodeWithTag("bankList").performScrollToNode(hasTestTag("senderPreset-Jawwal Pay"))
  rule.onNodeWithTag("senderPreset-Jawwal Pay").assertIsDisplayed().assertIsEnabled().performClick()
  rule.onNodeWithTag("senderAddress").assertTextContains("Jawwal Pay")
  rule.onNodeWithTag("senderAuto").assertIsOff()
  rule.onNodeWithText("إلغاء").performClick()
  rule.onNodeWithTag("senderAddress").assertDoesNotExist()
  rule.onNodeWithTag("bankSection-IMPORT").performClick()
  rule.onNodeWithTag("bankList").performScrollToNode(hasTestTag("previewImport"))
  rule.onNodeWithTag("previewImport").assertIsNotEnabled()
  assertEquals(PackageManager.PERMISSION_DENIED,ctx.checkSelfPermission("android.permission.READ_SMS"))
  assertEquals(PackageManager.PERMISSION_DENIED,ctx.checkSelfPermission("android.permission.RECEIVE_SMS"))
 }
}
