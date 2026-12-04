package com.fanjv.netproxy.feature.chain.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fanjv.netproxy.core.ui.userMessage
import com.fanjv.netproxy.feature.chain.data.ChainRepository
import com.fanjv.netproxy.feature.chain.model.Chain
import com.fanjv.netproxy.feature.chain.model.ChainMatch
import com.fanjv.netproxy.feature.chain.model.Chains
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class ChainViewModel(
    private val repository: ChainRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ChainUiState())
    val state = mutableState.asStateFlow()

    fun refresh() {
        if (state.value.isLoading || state.value.isSaving) return
        mutableState.update { it.copy(isLoading = true, error = "") }
        viewModelScope.launch {
            try {
                val status = repository.status()
                val chains = status.config
                mutableState.update {
                    it.copy(
                        hasLoaded = true,
                        isLoading = false,
                        draft = chains,
                        baseline = chains,
                        status = status,
                    )
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                mutableState.update { it.copy(isLoading = false, error = error.userMessage()) }
            }
        }
    }

    fun setEnabled(enabled: Boolean) {
        if (!state.value.hasLoaded) return
        mutableState.update { it.copy(draft = it.draft.copy(enabled = enabled)) }
    }

    fun setFallbackChain(value: String) {
        mutableState.update { it.copy(draft = it.draft.copy(fallbackChain = value)) }
    }

    fun setGlobalMinHops(value: Int) {
        mutableState.update { it.copy(draft = it.draft.copy(minHops = value)) }
    }

    fun setChainEnabled(index: Int, enabled: Boolean) {
        mutableState.update { state ->
            val chains = state.draft.chains.toMutableList()
            if (index in chains.indices) chains[index] = chains[index].copy(enabled = enabled)
            state.copy(draft = state.draft.copy(chains = chains))
        }
    }

    fun setChainPriority(index: Int, priority: Int) {
        mutableState.update { state ->
            val chains = state.draft.chains.toMutableList()
            if (index in chains.indices) chains[index] = chains[index].copy(priority = priority)
            state.copy(draft = state.draft.copy(chains = chains))
        }
    }

    fun setChainHops(index: Int, hops: List<String>) {
        mutableState.update { state ->
            val chains = state.draft.chains.toMutableList()
            if (index in chains.indices) chains[index] = chains[index].copy(hops = hops)
            state.copy(draft = state.draft.copy(chains = chains))
        }
    }

    fun setChainMatch(index: Int, match: ChainMatch) {
        mutableState.update { state ->
            val chains = state.draft.chains.toMutableList()
            if (index in chains.indices) chains[index] = chains[index].copy(match = match)
            state.copy(draft = state.draft.copy(chains = chains))
        }
    }

    fun addChain() {
        mutableState.update { state ->
            val chain = Chain(name = uniqueName(state.draft.chains), enabled = true, priority = nextPriority(state.draft.chains))
            state.copy(draft = state.draft.copy(chains = state.draft.chains + chain))
        }
    }

    fun removeChain(index: Int) {
        mutableState.update { state ->
            val chains = state.draft.chains.toMutableList()
            if (index in chains.indices) chains.removeAt(index)
            state.copy(draft = state.draft.copy(chains = chains))
        }
    }

    fun save() {
        if (!state.value.hasLoaded || state.value.isSaving) return
        val draft = state.value.draft
        mutableState.update { it.copy(isSaving = true, error = "") }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val status = repository.save(draft)
                mutableState.update {
                    it.copy(isSaving = false, baseline = draft, status = status, requiresReload = false)
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                mutableState.update { it.copy(isSaving = false, requiresReload = true, error = error.userMessage()) }
            }
        }
    }

    fun selectChain(name: String) {
        if (!state.value.hasLoaded || state.value.isSaving) return
        mutableState.update { it.copy(isSaving = true, error = "") }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val status = repository.select(name)
                mutableState.update { it.copy(isSaving = false, status = status) }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                mutableState.update { it.copy(isSaving = false, error = error.userMessage()) }
            }
        }
    }

    private fun uniqueName(chains: List<Chain>): String {
        val names = chains.map { it.name }.toSet()
        var index = 1
        while ("chain-$index" in names) index++
        return "chain-$index"
    }

    private fun nextPriority(chains: List<Chain>): Int =
        (chains.maxOfOrNull { it.priority } ?: 0) + 10
}
