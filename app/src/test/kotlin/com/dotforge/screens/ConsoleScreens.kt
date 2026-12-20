package com.dotforge.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import com.dotforge.AppGraph
import com.dotforge.device.DeviceProfile
import com.dotforge.ui.Nav
import com.dotforge.ui.Tab
import com.dotforge.ui.console.ConsoleScreen
import com.dotforge.ui.design.Tokens
import com.dotforge.ui.design.UndoSnackbarHost
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Console: each deck, its help, and the same screen previewed as a phone with Glyph lights. */
abstract class ConsoleScreens : ScreenshotTest() {
    private val f = "console"

    @After fun phoneBack() = AppGraph.setPreviewProfile(null)

    private fun settle() {
        rule.mainClock.advanceTimeBy(1_500)
        rule.waitForIdle()
    }

    private fun console() = show {
        UndoSnackbarHost { Box(Modifier.fillMaxSize().background(Tokens.Background)) { ConsoleScreen(Nav(Tab.HOME)) } }
        settle()
    }

    private fun tap(text: String) = rule.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)

    @Test fun decks() {
        console()
        capture(f, "01-sets")
        tap("Mix"); settle()
        capture(f, "02-mix")
        tap("Features"); settle()
        capture(f, "03-features")
        rule.onNodeWithContentDescription("About the Console").performSemanticsAction(SemanticsActions.OnClick); settle()
        capture(f, "04-help")
    }

    @Test fun previewedAsLights() {
        AppGraph.setPreviewProfile(DeviceProfile.Phone2a)
        console()
        capture(f, "05-sets-as-phone-2a")
        AppGraph.setPreviewProfile(DeviceProfile.Phone4a)
        settle()
        capture(f, "06-sets-as-phone-4a")
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ScreenshotApp::class, qualifiers = "w412dp-h917dp-xxhdpi")
class ConsolePhone3 : ConsoleScreens() {
    override val sizeName = "412x917"
    override val fontScale = 1f
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ScreenshotApp::class, qualifiers = "w360dp-h640dp-xhdpi")
class ConsoleSmall13 : ConsoleScreens() {
    override val sizeName = "360x640-font1.3"
    override val fontScale = 1.3f
}
