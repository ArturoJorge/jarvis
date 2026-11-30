package com.arturojorge.jarvis.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Send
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
import com.arturojorge.jarvis.chat.ChatScreen
import com.arturojorge.jarvis.chat.ChatViewModel
import com.arturojorge.jarvis.mail.MailsScreen
import com.arturojorge.jarvis.mail.MailsViewModel
import com.arturojorge.jarvis.settings.SettingsScreen
import com.arturojorge.jarvis.settings.SettingsViewModel
import com.arturojorge.jarvis.tomorrow.TomorrowScreen
import com.arturojorge.jarvis.tomorrow.TomorrowViewModel
import com.arturojorge.jarvis.week.WeekScreen
import com.arturojorge.jarvis.week.WeekViewModel
import java.time.ZonedDateTime

private val tabs = listOf("tomorrow" to "Mañana", "chat" to "Chat", "mails" to "Mails", "week" to "Semana")
private val tabIcons = mapOf(
    "tomorrow" to Icons.Default.Home, "chat" to Icons.Default.Send,
    "mails" to Icons.Default.Email, "week" to Icons.Default.DateRange,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JarvisNav() {
    val c = (LocalContext.current.applicationContext as JarvisApp).container
    val nav = rememberNavController()
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Jarvis") }, actions = {
                IconButton(onClick = { nav.navigate("settings") { launchSingleTop = true } }) {
                    Icon(Icons.Default.Settings, contentDescription = "Ajustes")
                }
            })
        },
        bottomBar = {
            NavigationBar {
                tabs.forEach { (r, label) ->
                    NavigationBarItem(
                        selected = route == r, icon = { Icon(tabIcons.getValue(r), contentDescription = null) }, label = { Text(label) },
                        onClick = { nav.navigate(r) { popUpTo("tomorrow") { saveState = true }; launchSingleTop = true; restoreState = true } },
                    )
                }
            }
        },
    ) { pad ->
        NavHost(nav, "tomorrow", Modifier.padding(pad)) {
            composable("tomorrow") {
                val vm: TomorrowViewModel = viewModel(factory = viewModelFactory {
                    initializer { TomorrowViewModel(c.calendarRepository, c.settingsStore) { ZonedDateTime.now() } }
                })
                TomorrowScreen(vm) { nav.navigate("settings") { launchSingleTop = true } }
            }
            composable("settings") {
                val vm: SettingsViewModel = viewModel(factory = viewModelFactory {
                    initializer { SettingsViewModel(c.settingsStore, c.urgencyRulesStore, c.apiKeyStore, c.googleAuth) }
                })
                SettingsScreen(vm)
            }
            composable("chat") {
                val vm: ChatViewModel = viewModel(factory = viewModelFactory {
                    initializer { ChatViewModel(c.chatEngine, c.calendarRepository, c.tasksRepository, c.urgencyRulesStore) }
                })
                ChatScreen(vm)
            }
            composable("mails") {
                val vm: MailsViewModel = viewModel(factory = viewModelFactory {
                    initializer { MailsViewModel(c.gmailRepository::recentInbox, c.mailSummarizer, c.urgencyRulesStore, c.dailySummaryStore) { ZonedDateTime.now() } }
                })
                MailsScreen(vm) { nav.navigate("settings") { launchSingleTop = true } }
            }
            composable("week") {
                val vm: WeekViewModel = viewModel(factory = viewModelFactory {
                    initializer { WeekViewModel(c.calendarRepository, c.tasksRepository) { ZonedDateTime.now() } }
                })
                WeekScreen(vm) { nav.navigate("settings") { launchSingleTop = true } }
            }
        }
    }
}
