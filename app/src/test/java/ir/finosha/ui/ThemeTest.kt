package ir.finosha.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.graphics.createBitmap
import ir.finosha.App
import ir.finosha.ui.home.HomeScreen
import ir.finosha.ui.home.sampleLedger
import ir.finosha.ui.components.toJalali
import ir.finosha.ui.theme.Palettes
import ir.finosha.ui.theme.ThemeChoice
import ir.finosha.ui.theme.ThemeMode
import java.io.File
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-xhdpi")
class ThemeTest {
    @get:Rule
    val compose = createComposeRule()

    private var theme by mutableStateOf(ThemeChoice(Palettes.Petrol, ThemeMode.LIGHT))

    /** Draws the main window. captureToImage() waits for a frame that Robolectric never delivers. */
    private fun screenshot(): Bitmap {
        val root = compose.onNodeWithTag("balance-card").fetchSemanticsNode().root as ViewRootForTest
        return compose.runOnIdle {
            createBitmap(root.view.width, root.view.height).also { root.view.draw(Canvas(it)) }
        }
    }

    /** Samples the middle of the card's top padding, where nothing else is drawn. */
    private fun cardColor(): Color {
        val card = compose.onNodeWithTag("balance-card").fetchSemanticsNode().boundsInRoot
        return Color(screenshot().getPixel(card.center.x.toInt(), card.top.toInt() + 8))
    }

    private fun showFixture() {
        compose.setContent {
            App(theme, onThemeChange = { theme = it }) { openThemes ->
                HomeScreen("حساب حقوق", "بانک ملت", sampleLedger(), openThemes)
            }
        }
    }

    @Test
    fun `changing the theme state recolors a running screen`() {
        showFixture()
        for (palette in Palettes.all) {
            for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
                theme = ThemeChoice(palette, mode)
                compose.waitForIdle()
                val expected = if (mode == ThemeMode.DARK) palette.dark else palette.light
                assertEquals("${palette.id} $mode", expected.card, cardColor())
                // View the results in app/build/screenshots.
                val file = File("build/screenshots/${palette.id}-$mode.png").apply { parentFile!!.mkdirs() }
                file.outputStream().use { screenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }

    @Test
    fun `picker changes the palette`() {
        showFixture()
        compose.onNodeWithContentDescription("رنگ برنامه").performClick()
        compose.onNodeWithText(Palettes.Blue.name).performClick()
        compose.waitForIdle()
        assertEquals(Palettes.Blue, theme.palette)
        assertEquals(Palettes.Blue.light.card, cardColor())
    }

    @Test
    fun `hiding the balance removes it from the screen`() {
        showFixture()
        val balance = "۹٬۹۰۰٬۰۰۰"
        compose.onNodeWithText(balance, substring = true).assertExists()
        compose.onNodeWithContentDescription("پنهان کردن مانده").performClick()
        compose.onNodeWithText(balance, substring = true).assertDoesNotExist()
    }

    @Test
    fun `shows Jalali dates with Persian digits`() {
        val date = Instant.parse("2026-12-23T09:00:00Z").toJalali(ZoneId.of("Asia/Tehran"))
        assertEquals("۱۴۰۵/۱۰/۰۲  ۱۲:۳۰", date)
    }

    @Test
    fun `every palette keeps text readable`() {
        for (palette in Palettes.all) for (c in listOf(palette.light, palette.dark)) {
            val pairs = mapOf(
                "text on canvas" to (c.text to c.canvas),
                "text on surface" to (c.text to c.surface),
                "muted text on canvas" to (c.textMuted to c.canvas),
                "muted text on surface" to (c.textMuted to c.surface),
                "income" to (c.income to c.surface),
                "expense" to (c.expense to c.surface),
                "balance card" to (c.onCard to c.card),
                "button" to (c.onAction to c.action),
            )
            for ((name, pair) in pairs) {
                val ratio = contrast(pair.first, pair.second)
                assertTrue("${palette.id}: $name contrast is $ratio, needs 4.5", ratio >= 4.5f)
            }
        }
    }

    private fun contrast(a: Color, b: Color): Float {
        val (low, high) = listOf(a.luminance(), b.luminance()).sorted()
        return (high + 0.05f) / (low + 0.05f)
    }
}
