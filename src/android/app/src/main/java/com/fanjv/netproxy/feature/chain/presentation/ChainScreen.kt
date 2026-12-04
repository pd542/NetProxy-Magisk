package com.fanjv.netproxy.feature.chain.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fanjv.netproxy.R
import com.fanjv.netproxy.core.di.netProxyViewModel
import com.fanjv.netproxy.core.ui.component.*
import com.fanjv.netproxy.core.ui.component.chromeIcon
import com.fanjv.netproxy.feature.chain.model.ChainMatch
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
internal fun ChainScreen(
    onBack: () -> Unit,
    viewModel: ChainViewModel = netProxyViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberBlurBackdrop()
    val enabled = state.hasLoaded && !state.isSaving && !state.requiresReload
    val commitOnLeave = rememberCommitOnLeave(viewModel::save)
    val leave: () -> Unit = { commitOnLeave(onBack) }

    BackHandler(state.hasPending || state.isSaving) { leave() }
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose {}
    }

    Scaffold(topBar = {
        BlurredBar(backdrop) {
            AdaptiveTopAppBar(
                title = stringResource(R.string.chain_settings),
                color = if (backdrop != null) Color.Transparent else MiuixTheme.colorScheme.surface,
                scrollBehavior = scrollBehavior,
                navigationIcon = { BackIconButton(onClick = leave) },
                actions = {
                    if (state.hasPending) {
                        AppBarButton(enabled = enabled, onClick = viewModel::save) {
                            Icon(chromeIcon(MiuixIcons.Ok), stringResource(R.string.chain_save))
                        }
                    }
                },
            )
        }
    }) { padding ->
        Box(Modifier.fillMaxSize().then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)) {
            if (!state.hasLoaded) {
                ContentStatus(padding, stringResource(R.string.chain_read_failed), loading = state.error.isBlank())
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().scrollEndHaptic().overScrollVertical()
                        .nestedScroll(scrollBehavior.nestedScrollConnection).padding(horizontal = 12.dp),
                    contentPadding = padding,
                    overscrollEffect = null,
                ) {
                    item("master") {
                        if (state.error.isNotBlank()) Text(state.error, Modifier.padding(14.dp), color = MiuixTheme.colorScheme.error)
                        SmallTitle(stringResource(R.string.chain_master), insideMargin = PaddingValues(start = 14.dp, top = 20.dp, end = 14.dp, bottom = 8.dp))
                        AppContentCard {
                            SwitchPreference(
                                title = stringResource(R.string.chain_master_switch),
                                checked = state.draft.enabled,
                                enabled = enabled,
                                onCheckedChange = viewModel::setEnabled,
                            )
                            GlassTextField(
                                value = state.draft.fallbackChain,
                                onValueChange = viewModel::setFallbackChain,
                                label = stringResource(R.string.chain_fallback_chain),
                                maxLines = 1,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                            GlassTextField(
                                value = state.draft.minHops.toString(),
                                onValueChange = { value -> value.toIntOrNull()?.let(viewModel::setGlobalMinHops) },
                                label = stringResource(R.string.chain_global_min_hops),
                                maxLines = 1,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                        }
                    }
                    itemsIndexed(state.draft.chains, key = { _, chain -> chain.name }) { index, chain ->
                        ChainCard(
                            name = chain.name,
                            enabled = chain.enabled,
                            priority = chain.priority,
                            hops = chain.hops,
                            match = chain.match,
                            onEnabled = { viewModel.setChainEnabled(index, it) },
                            onPriority = { viewModel.setChainPriority(index, it) },
                            onHops = { viewModel.setChainHops(index, it) },
                            onMatch = { viewModel.setChainMatch(index, it) },
                            onDelete = { viewModel.removeChain(index) },
                        )
                    }
                    item("add") {
                        AppDialogButton(stringResource(R.string.chain_add), modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), onClick = viewModel::addChain)
                    }
                    item("bottom") { Spacer(Modifier.height(12.dp)) }
                }
            }
        }
    }
}

@Composable
private fun ChainCard(
    name: String,
    enabled: Boolean,
    priority: Int,
    hops: List<String>,
    match: ChainMatch,
    onEnabled: (Boolean) -> Unit,
    onPriority: (Int) -> Unit,
    onHops: (List<String>) -> Unit,
    onMatch: (ChainMatch) -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    AppContentCard {
        SwitchPreference(title = name, checked = enabled, onCheckedChange = onEnabled)
        TextButton(if (expanded) stringResource(R.string.chain_collapse) else stringResource(R.string.chain_edit), onClick = { expanded = !expanded })
        if (expanded) {
            GlassTextField(value = priority.toString(), onValueChange = { v -> v.toIntOrNull()?.let(onPriority) },
                label = stringResource(R.string.chain_priority), maxLines = 1,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp))
            GlassTextField(value = hops.joinToString(","), onValueChange = { text ->
                onHops(text.split(",").map { it.trim() }.filter { it.isNotEmpty() })
            }, label = stringResource(R.string.chain_hops), maxLines = 1,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp))
            GlassTextField(value = match.networkType, onValueChange = { v -> onMatch(match.copy(networkType = v)) },
                label = stringResource(R.string.chain_match_network_type), maxLines = 1,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp))
            GlassTextField(value = match.ssid.joinToString(","), onValueChange = { v -> onMatch(match.copy(ssid = splitList(v))) },
                label = stringResource(R.string.chain_match_ssid), maxLines = 1,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp))
            GlassTextField(value = match.mcc.joinToString(","), onValueChange = { v -> onMatch(match.copy(mcc = splitList(v))) },
                label = stringResource(R.string.chain_match_mcc), maxLines = 1,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp))
            GlassTextField(value = match.mnc.joinToString(","), onValueChange = { v -> onMatch(match.copy(mnc = splitList(v))) },
                label = stringResource(R.string.chain_match_mnc), maxLines = 1,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp))
            GlassTextField(value = match.iccid.joinToString(","), onValueChange = { v -> onMatch(match.copy(iccid = splitList(v))) },
                label = stringResource(R.string.chain_match_iccid), maxLines = 1,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp))
            AppDialogButton(stringResource(R.string.chain_delete), modifier = Modifier.fillMaxWidth().padding(14.dp), onClick = onDelete)
        }
    }
}

private fun splitList(value: String): List<String> = value.split(",").map { it.trim() }.filter { it.isNotEmpty() }
