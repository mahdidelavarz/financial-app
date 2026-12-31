package ir.finosha

import android.os.Bundle
import androidx.activity.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.finosha.ui.home.HomeScreen
import ir.finosha.ui.sms.SmsSourceSheet
import ir.finosha.data.sms.MehrImporter
import ir.finosha.ui.entry.TransferSheet
import ir.finosha.ui.entry.TransferViewModel
import ir.finosha.ui.entry.EntryDraft
import ir.finosha.ui.entry.EntrySheet
import ir.finosha.ui.entry.EntryViewModel
import ir.finosha.ui.account.SetupState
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dagger.hilt.android.AndroidEntryPoint
import ir.finosha.ui.theme.AppTheme
import ir.finosha.ui.theme.ThemeChoice
import ir.finosha.ui.theme.ThemePicker
import ir.finosha.ui.theme.ThemeStore
import ir.finosha.ui.theme.isDark
import javax.inject.Inject
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val transfer by viewModels<TransferViewModel>()
    private val editor by viewModels<EntryViewModel>()
    private val setup by viewModels<AccountSetupViewModel>()
    @Inject internal lateinit var importer: MehrImporter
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
                App(current, onThemeChange = { scope.launch { themeStore.save(it) } }) { openThemes ->
                    when (val screen = state) {
                        is SetupState.Pending -> AccountSetupScreen(
                            screen, setup::edit, setup::submit, setup::confirm, setup::load, openThemes, setup::cancelAdd,
                        )
                        is SetupState.Ready -> {
                            val account = screen.snapshot.account
                            var choosingSource by rememberSaveable(account.id) { mutableStateOf(false) }
                            if (choosingSource) {
                                SmsSourceSheet(screen.snapshot, importer) { choosingSource = false }
                            }
                            HomeScreen(account.name, account.bank, screen.snapshot.ledger, openThemes,
                                portfolio = screen.portfolio, selectedId = account.id,
                                selectAccount = setup::select, addAccount = setup::addAccount,
                                onSmsSource = { choosingSource = true },
                                onTransfer = { transfer.open(account, it) },
                                onEntry = { entry, unit ->
                                    if (entry?.transferKey != null) transfer.open(account, unit, entry)
                                    else editor.open(EntryDraft.start(account, unit, entry))
                                },
                                onOpening = { unit -> editor.open(EntryDraft.start(account, unit, opening = true)) },
                            )
                            val draft by transfer.state.collectAsStateWithLifecycle()
                            draft?.let { TransferSheet(it, screen.portfolio, transfer) }
                            val editing by editor.state.collectAsStateWithLifecycle()
                            editing?.let {
                                EntrySheet(it, editor::edit, editor::submit, editor::confirm, editor::requestDelete, editor::close)
                            }
                        }
                    }
                }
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
    content: @Composable (() -> Unit) -> Unit,
) = AppTheme(theme) {
    var pickingTheme by rememberSaveable { mutableStateOf(false) }
    content { pickingTheme = true }
    if (pickingTheme) {
        ModalBottomSheet(onDismissRequest = { pickingTheme = false }) {
            ThemePicker(theme, onThemeChange)
        }
    }
}
