package com.forja.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.forja.app.ui.components.pressable
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx

private data class TabItem(val label: String, val icon: ImageVector)

private val tabs = listOf(
    TabItem("Inicio", Icons.Rounded.Landscape),
    TabItem("Entrenar", Icons.Rounded.FitnessCenter),
    TabItem("Progreso", Icons.Rounded.BarChart),
    TabItem("Coach", Icons.Rounded.ChatBubble),
    TabItem("Equipo", Icons.Rounded.Groups),
)

@Composable
fun MainTabs(nav: NavController) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(com.forja.app.work.DeepLink.tab) { com.forja.app.work.DeepLink.tab?.let { tab = it; com.forja.app.work.DeepLink.tab = null } }
    androidx.compose.runtime.LaunchedEffect(com.forja.app.Invite.code) { if (com.forja.app.Invite.code != null) tab = 4 }
    Column(Modifier.fillMaxSize().background(Fx.Bg)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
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
                        2 -> ProgressScreen(nav)
                        3 -> CoachScreen(nav)
                        else -> FriendsScreen(nav)
                    }
                }
            }
        }
        BottomBar(tab) { tab = it }
    }
}

@Composable
private fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Fx.Surface).navigationBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Fx.Line))
        BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            val itemW = maxWidth / tabs.size
            val x by animateDpAsState(itemW * selected + (itemW - 56.dp) / 2, spring(dampingRatio = 0.7f, stiffness = 500f), label = "ind")
            Box(Modifier.offset(x = x, y = 2.dp).width(56.dp).height(32.dp).clip(Rx.Control).background(Fx.EmberDeep))
            Row(Modifier.fillMaxWidth()) {
                tabs.forEachIndexed { i, item ->
                    val c by animateColorAsState(if (i == selected) Fx.Ember else Fx.Sub, tween(200), label = "tabc")
                    Column(
                        Modifier.weight(1f).pressable({ onSelect(i) }).padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.height(28.dp), contentAlignment = Alignment.Center) {
                            Icon(item.icon, contentDescription = item.label, tint = c, modifier = Modifier.size(24.dp))
                        }
                        Text(item.label, style = MaterialTheme.typography.labelSmall, color = c)
                    }
                }
            }
        }
    }
}


