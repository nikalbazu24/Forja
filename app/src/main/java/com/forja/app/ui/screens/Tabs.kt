@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.forja.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.forja.app.ui.components.TopBar
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.LocalBarSpace
import com.forja.app.ui.theme.Rx

private data class TabItem(val label: String, val icon: ImageVector)

private val tabs = listOf(
    TabItem("Inicio", Icons.Rounded.Home),
    TabItem("Entrenar", Icons.Rounded.FitnessCenter),
    TabItem("Comida", Icons.Rounded.Restaurant),
    TabItem("Progreso", Icons.Rounded.BarChart),
    TabItem("Coach", Icons.Rounded.ChatBubble),
    TabItem("Amigos", Icons.Rounded.Groups),
)

@Composable
fun MainTabs(nav: NavController) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(com.forja.app.work.DeepLink.tab) { com.forja.app.work.DeepLink.tab?.let { tab = it; com.forja.app.work.DeepLink.tab = null } }
    // Un enlace de invitación abre el equipo una sola vez.
    LaunchedEffect(com.forja.app.Invite.code) { com.forja.app.Invite.code?.let { if (SessionFlags.invite != it) { SessionFlags.invite = it; SessionFlags.social = 1; tab = 5 } } }
    LaunchedEffect(com.forja.app.Invite.group) { if (com.forja.app.Invite.group != null) { SessionFlags.social = 0; tab = 5 } }
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as com.forja.app.ForjaApp
    val shared by app.social.shared.collectAsState()
    LaunchedEffect(tab == 0) { if (com.forja.app.data.SocialApi.enabled) runCatching { app.social.refreshShared() } }
    NewsOnOpen()
    val fresh by com.forja.app.LocalRepo.current.newTips.collectAsState(initial = 0)
    BackHandler(tab != 0) { tab = 0 }
    val keyboard = com.forja.app.ui.components.keyboardHeight()
    CompositionLocalProvider(LocalBarSpace provides 84.dp) {
        Box(Modifier.fillMaxSize().background(Fx.Bg)) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(tween(300)) { dir * it / 6 } + fadeIn(tween(300))) togetherWith
                        (slideOutHorizontally(tween(250)) { -dir * it / 8 } + fadeOut(tween(180)))
                },
                label = "tabs",
            ) { t ->
                if (t == 0) HomeScreen(nav, goToTab = { tab = it })
                else Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    when (t) {
                        1 -> RoutineScreen(nav)
                        2 -> FoodScreen(nav)
                        3 -> ProgressScreen(nav)
                        4 -> CoachScreen(nav) { tab = it }
                        else -> SocialTab(nav) { tab = it }
                    }
                }
            }
            if (!(tab == 4 && keyboard > 0.dp)) BottomBar(tab, setOfNotNull(4.takeIf { fresh > 0 }, 5.takeIf { shared.any { it.fresh } }), Modifier.align(Alignment.BottomCenter)) { tab = it }
        }
    }
}

/** Barra flotante: la pestaña abierta muestra su nombre; las demás, solo el ícono. */
@Composable
private fun BottomBar(selected: Int, news: Set<Int>, modifier: Modifier, onSelect: (Int) -> Unit) {
    Row(
        modifier.navigationBarsPadding().padding(horizontal = 18.dp, vertical = 12.dp).widthIn(max = 460.dp).fillMaxWidth()
            .shadow(14.dp, Rx.Round, ambientColor = Color(0x55000000), spotColor = Color(0x55000000)).clip(Rx.Round).background(Fx.Bar).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        tabs.forEachIndexed { i, item ->
            val on = i == selected
            val w by animateFloatAsState(if (on) 2.7f else 1f, tween(260), label = "tabw")
            val bg by animateColorAsState(if (on) Fx.Ink else Color.Transparent, tween(200), label = "tabbg")
            val c by animateColorAsState(if (on) Fx.OnInk else Fx.Text, tween(200), label = "tabc")
            Row(
                Modifier.weight(w).height(54.dp).selectable(on, role = Role.Tab, onClick = { onSelect(i) }, interactionSource = remember { MutableInteractionSource() }, indication = null).clip(Rx.Round).background(bg),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    Icon(item.icon, contentDescription = if (on) null else item.label, tint = c, modifier = Modifier.size(24.dp))
                    if (i in news && !on) Box(Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp).size(13.dp).semantics { contentDescription = if (i == 4) "Consejos nuevos" else "Te compartieron una rutina" }.clip(CircleShape).background(Fx.Bar).padding(2.dp).clip(CircleShape).background(Fx.Action))
                }
                if (on) { Spacer(Modifier.width(7.dp)); Text(item.label, style = MaterialTheme.typography.labelMedium, color = c, maxLines = 1, softWrap = false) }
            }
        }
    }
}

/** Tus amigos, a pantalla completa. */
@Composable
fun TeamScreen(nav: NavController, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Fx.Bg).statusBarsPadding().navigationBarsPadding()) {
        TopBar("Amigos", onBack)
        FriendsScreen(nav)
    }
}
