package com.mahdidelavarz.finance

import android.os.Bundle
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
import com.mahdidelavarz.finance.ui.home.HomeScreen
import com.mahdidelavarz.finance.ui.home.sampleLedger
import com.mahdidelavarz.finance.ui.theme.AppTheme
import com.mahdidelavarz.finance.ui.theme.ThemeChoice
import com.mahdidelavarz.finance.ui.theme.ThemePicker
import com.mahdidelavarz.finance.ui.theme.ThemeStore
import com.mahdidelavarz.finance.ui.theme.isDark
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = ThemeStore(applicationContext)
        setContent {
            val scope = rememberCoroutineScope()
            // Null until the saved choice loads, so the wrong colors never flash.
            val choice by store.choice.collectAsState(initial = null)
            choice?.let { current ->
                val dark = current.isDark()
                LaunchedEffect(dark) {
                    val bars = SystemBarStyle.auto(TRANSPARENT, TRANSPARENT) { dark }
                    enableEdgeToEdge(bars, bars)
                }
                App(current, onThemeChange = { scope.launch { store.save(it) } })
            }
        }
    }
}

private const val TRANSPARENT = android.graphics.Color.TRANSPARENT

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(theme: ThemeChoice, onThemeChange: (ThemeChoice) -> Unit) = AppTheme(theme) {
    var pickingTheme by rememberSaveable { mutableStateOf(false) }
    val ledger = remember { sampleLedger() }
    HomeScreen(
        accountName = "حساب حقوق",
        bankName = "بانک ملت",
        ledger = ledger,
        onOpenThemes = { pickingTheme = true },
        onAddEntry = {}, // The entry form is the next step.
    )
    if (pickingTheme) {
        ModalBottomSheet(onDismissRequest = { pickingTheme = false }) {
            ThemePicker(theme, onThemeChange)
        }
    }
}
