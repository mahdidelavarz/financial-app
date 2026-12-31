package ir.finosha

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import ir.finosha.ui.account.AccountSetupScreen
import ir.finosha.ui.account.AccountSetupViewModel
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dagger.hilt.android.AndroidEntryPoint
import ir.finosha.ui.home.HomeScreen
import ir.finosha.ui.home.sampleLedger
import ir.finosha.ui.theme.AppTheme
import ir.finosha.ui.theme.ThemeChoice
import ir.finosha.ui.theme.ThemePicker
import ir.finosha.ui.theme.ThemeStore
import ir.finosha.ui.theme.isDark
import javax.inject.Inject
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val setup by viewModels<AccountSetupViewModel>()
    @Inject lateinit var themeStore: ThemeStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val scope = rememberCoroutineScope()
            // Null until the saved choice loads, so the wrong colors never flash.
            val choice by themeStore.choice.collectAsState(initial = null)
            choice?.let { current ->
                val dark = current.isDark()
                LaunchedEffect(dark) {
                    val bars = SystemBarStyle.auto(TRANSPARENT, TRANSPARENT) { dark }
                    enableEdgeToEdge(bars, bars)
                }
                val state by setup.state.collectAsStateWithLifecycle()
                var demo by rememberSaveable { mutableStateOf(false) }
                BackHandler(demo) { demo = false }
                App(current, onThemeChange = { scope.launch { themeStore.save(it) } },
                    setupContent = { openThemes ->
                        if (demo) {
                            Column(Modifier.fillMaxSize().background(AppTheme.colors.canvas).statusBarsPadding()) {
                                TextButton({ demo = false }) { Text("بازگشت به حساب • داده‌های نمونه") }
                                SampleScreen(openThemes)
                            }
                        } else {
                            AccountSetupScreen(state, setup::edit, setup::submit, setup::load,
                                preview = { demo = true }, chooseTheme = openThemes)
                        }
                    })
            }
        }
    }
}

private const val TRANSPARENT = android.graphics.Color.TRANSPARENT

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(
    theme: ThemeChoice,
    onThemeChange: (ThemeChoice) -> Unit,
    setupContent: @Composable (() -> Unit) -> Unit = { SampleScreen(it) },
) = AppTheme(theme) {
    var pickingTheme by rememberSaveable { mutableStateOf(false) }
    setupContent { pickingTheme = true }
    if (pickingTheme) {
        ModalBottomSheet(onDismissRequest = { pickingTheme = false }) {
            ThemePicker(theme, onThemeChange)
        }
    }
}

@Composable
private fun SampleScreen(openThemes: () -> Unit) {
    val ledger = remember { sampleLedger() }
    HomeScreen(
        accountName = "حساب حقوق",
        bankName = "بانک ملت",
        ledger = ledger,
        onOpenThemes = openThemes,
        onAddEntry = {}, // The entry form is the next step.
    )
}
