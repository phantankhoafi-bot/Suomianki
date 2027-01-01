package com.example

import android.content.Context
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `main activity launches cleanly with compose tree`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertTrue("Expected non-blank app_name", context.getString(R.string.app_name).isNotBlank())
        composeRule.waitForIdle()
        // Either AuthScreen (when Firebase is configured) or StudyScreen (offline mode) renders
        val hasStudy = runCatching {
            composeRule.onNodeWithTag("nav_tab_study").assertExists()
            true
        }.getOrDefault(false)
        val hasAuth = runCatching {
            composeRule.onNodeWithTag("google_sign_in_button").assertExists()
            true
        }.getOrDefault(false)
        assertTrue("Expected either Study tab or Google Sign-In screen to be rendered", hasStudy || hasAuth)
    }

    @Test
    fun `app container and main viewmodel initialize safely without FirebaseApp`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        FirebaseApp.clearInstancesForTest()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertNotNull(activity)
        controller.pause().stop().destroy()
    }
}
