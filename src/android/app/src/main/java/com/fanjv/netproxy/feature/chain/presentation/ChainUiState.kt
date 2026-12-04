package com.fanjv.netproxy.feature.chain.presentation

import androidx.compose.runtime.Immutable
import com.fanjv.netproxy.feature.chain.model.ChainStatus
import com.fanjv.netproxy.feature.chain.model.Chains

/** 链路编辑器 UI 状态。 */
@Immutable
internal data class ChainUiState(
    val hasLoaded: Boolean = false,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val error: String = "",
    /** 当前编辑中的完整配置（未提交）。 */
    val draft: Chains = Chains(),
    /** 已持久化的基线配置，用于判断是否有未保存修改。 */
    val baseline: Chains? = null,
    /** 后端运行时状态（用于展示当前命中的链路）。 */
    val status: ChainStatus? = null,
    val requiresReload: Boolean = false,
) {
    val hasPending get() = baseline != null && draft != baseline
}

/** 单条链路的编辑表单（hops 用换行分隔的文本编辑）。 */
@Immutable
internal data class ChainDraft(
    val name: String = "",
    val enabled: Boolean = true,
    val priority: Int = 0,
    val networkType: String = "",
    val ssid: String = "",
    val mcc: String = "",
    val mnc: String = "",
    val iccid: String = "",
    val hops: String = "",
    val minHops: Int = 0,
)
