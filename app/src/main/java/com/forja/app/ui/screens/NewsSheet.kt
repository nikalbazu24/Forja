package com.forja.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.forja.app.LocalRepo
import com.forja.app.data.News
import com.forja.app.data.NewsEntry
import com.forja.app.domain.PudoMood
import com.forja.app.ui.components.PrimaryButton
import com.forja.app.ui.components.Pudo
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Tras actualizar, cuenta una sola vez qué cambió. Quien recién instala no lo ve: para esa persona todo es nuevo. */
@Composable
fun NewsOnOpen() {
    val repo = LocalRepo.current; val context = LocalContext.current; val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<NewsEntry>>(emptyList()) }
    LaunchedEffect(Unit) { list = runCatching { News.fresh(News.read(context), repo.settings.newsSeen.first()) }.getOrDefault(emptyList()) }
    if (list.isNotEmpty()) NewsSheet(list) { val top = list.maxOf { it.id }; list = emptyList(); scope.launch { repo.settings.setNewsSeen(top) } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsSheet(list: List<NewsEntry>, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Bg) { NewsBody(list, onClose) }
}

@Composable
fun NewsBody(list: List<NewsEntry>, onClose: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            list.forEachIndexed { i, n ->
                Row(Modifier.padding(top = if (i == 0) 0.dp else 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (i == 0) Pudo(PudoMood.PROUD, Modifier.size(92.dp))
                    Column(Modifier.padding(start = if (i == 0) 12.dp else 0.dp)) {
                        if (i == 0) Text("Novedades", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
                        Text(n.title, style = MaterialTheme.typography.headlineSmall)
                    }
                }
                n.items.forEach {
                    Column(Modifier.fillMaxWidth().clip(Rx.Card).background(Fx.Surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(it.title, style = MaterialTheme.typography.titleMedium)
                        Text(it.text, style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
                    }
                }
            }
        }
        PrimaryButton("Entendido", Modifier.fillMaxWidth().padding(top = 14.dp), onClick = onClose)
    }
}
