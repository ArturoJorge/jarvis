package com.arturojorge.jarvis.ui

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.arturojorge.jarvis.JarvisApp
import com.arturojorge.jarvis.chat.ChatViewModel
import com.arturojorge.jarvis.mail.MailsScreen
import com.arturojorge.jarvis.mail.MailsViewModel
import com.arturojorge.jarvis.settings.SettingsScreen
import com.arturojorge.jarvis.settings.SettingsViewModel
import com.arturojorge.jarvis.tomorrow.TomorrowViewModel
import com.arturojorge.jarvis.week.WeekScreen
import com.arturojorge.jarvis.week.WeekViewModel
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val tabs = listOf("Inicio" to Icons.Default.Home, "Mails" to Icons.Default.Email, "Semana" to Icons.Default.DateRange)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JarvisNav(talkRequests: StateFlow<Int>) {
    val c = (LocalContext.current.applicationContext as JarvisApp).container
    val nav = rememberNavController()
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    // Las pestañas viven en un pager: se cambian tocando la barra o deslizando a los lados.
    val pager = rememberPagerState { tabs.size }
    val scope = rememberCoroutineScope()
    val talk by talkRequests.collectAsState()
    // El atajo "Hablar": desde Ajustes o desde otra pestaña, vuelve a Inicio.
    var handledTalk by rememberSaveable { mutableIntStateOf(talk) }
    LaunchedEffect(talk) {
        if (talk > handledTalk) {
            handledTalk = talk
            nav.popBackStack("tabs", inclusive = false)
            pager.scrollToPage(0)
        }
    }
    val openSettings = { nav.navigate("settings") { launchSingleTop = true } }
    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Jarvis") }, actions = {
                IconButton(onClick = openSettings) { Icon(Icons.Default.Settings, contentDescription = "Ajustes") }
            })
        },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(
                        selected = route == "tabs" && pager.currentPage == i,
                        icon = { Icon(icon, contentDescription = null) }, label = { Text(label) },
                        onClick = {
                            if (route != "tabs") nav.popBackStack("tabs", inclusive = false)
                            scope.launch { pager.animateScrollToPage(i) }
                        },
                    )
                }
            }
        },
    ) { pad ->
        // Con el teclado abierto el contenido se achica en vez de que Android suba toda la pantalla.
        NavHost(nav, "tabs", Modifier.padding(pad).consumeWindowInsets(pad).imePadding()) {
            composable("tabs") {
                // Los ViewModels quedan en el destino "tabs": la conversación y lo cargado sobreviven al cambiar de pestaña o ir a Ajustes.
                val home: TomorrowViewModel = viewModel(factory = viewModelFactory {
                    initializer { TomorrowViewModel(c.calendarRepository, c.settingsStore) { ZonedDateTime.now() } }
                })
                val chat: ChatViewModel = viewModel(factory = viewModelFactory {
                    initializer { ChatViewModel(c.chatEngine, c.calendarRepository, c.tasksRepository, c.urgencyRulesStore) }
                })
                val mails: MailsViewModel = viewModel(factory = viewModelFactory {
                    initializer {
                        MailsViewModel(c.gmailRepository::recentInbox, c.mailSummarizer, c.urgencyRulesStore, c.dailySummaryStore, c.gmailRepository::unreadIds, c.useClaudeForMails) {
                            ZonedDateTime.now()
                        }
                    }
                })
                val week: WeekViewModel = viewModel(factory = viewModelFactory {
                    initializer { WeekViewModel(c.calendarRepository, c.tasksRepository, { c.settingsStore.settings.first().dailyLimitHours }) { ZonedDateTime.now() } }
                })
                HorizontalPager(pager) { page ->
                    when (page) {
                        0 -> HomeScreen(home, chat, openSettings, talk)
                        1 -> MailsScreen(mails, openSettings)
                        else -> WeekScreen(week, openSettings)
                    }
                }
            }
            composable("settings") {
                val vm: SettingsViewModel = viewModel(factory = viewModelFactory {
                    initializer { SettingsViewModel(c.settingsStore, c.urgencyRulesStore, c.apiKeyStore, c.googleAuth, c.usageStore) }
                })
                SettingsScreen(vm)
            }
        }
    }
}
