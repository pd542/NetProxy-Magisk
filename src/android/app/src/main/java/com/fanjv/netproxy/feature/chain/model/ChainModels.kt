package com.fanjv.netproxy.feature.chain.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** 链路匹配条件，按网络类型 / SSID / 运营商码 / ICCID 命中。 */
@Immutable
@Serializable
data class ChainMatch(
    @SerialName("network_type") val networkType: String = "",
    val ssid: List<String> = emptyList(),
    val mcc: List<String> = emptyList(),
    val mnc: List<String> = emptyList(),
    val iccid: List<String> = emptyList(),
)

/** 单条链路的出站覆盖（编辑器中暂不细化，保留结构透传）。 */
@Immutable
@Serializable
data class ChainOverrides(
    @SerialName("dns") val dns: JsonElement? = null,
    @SerialName("routing") val routing: JsonElement? = null,
    @SerialName("apps") val apps: ChainAppOverride? = null,
)

@Immutable
@Serializable
data class ChainAppOverride(
    val mode: String = "extend",
    @SerialName("package_names") val packageNames: List<String> = emptyList(),
)

/** 一条可命中的代理链路。Hops 依次为 入口 → hop0 → hop1 → … → 出口。 */
@Immutable
@Serializable
data class Chain(
    val name: String = "",
    val enabled: Boolean = true,
    val priority: Int = 0,
    val match: ChainMatch = ChainMatch(),
    val hops: List<String> = emptyList(),
    @SerialName("min_hops") val minHops: Int = 0,
    @SerialName("on_empty") val onEmpty: String = "",
    @SerialName("override") val overrides: ChainOverrides? = null,
)

/** chains.json 顶层配置。 */
@Immutable
@Serializable
data class Chains(
    val version: Int = 1,
    val enabled: Boolean = false,
    @SerialName("min_hops") val minHops: Int = 2,
    @SerialName("fallback_chain") val fallbackChain: String = "direct",
    val chains: List<Chain> = emptyList(),
)

/** 网络身份，用于链路匹配展示。 */
@Immutable
@Serializable
data class ChainNetworkIdentity(
    @SerialName("network_type") val networkType: String = "",
    val ssid: String = "",
    val mcc: String = "",
    val mnc: String = "",
    val iccid: String = "",
)

/** 最近一次链路解析结果。 */
@Immutable
@Serializable
data class ChainSelection(
    val active: Boolean = false,
    val chain: String = "",
    val mode: String = "",
    val entry: String = "",
    val hops: List<String> = emptyList(),
    val original: List<String> = emptyList(),
    val skipped: List<String> = emptyList(),
    val fallback: String = "",
    val reason: String = "",
    val degraded: Boolean = false,
    @SerialName("min_hops") val minHops: Int = 0,
    val disabled: Boolean = false,
    val network: ChainNetworkIdentity = ChainNetworkIdentity(),
)

/** 单条链路摘要（后端返回）。 */
@Immutable
@Serializable
data class ChainSummary(
    val name: String = "",
    val enabled: Boolean = true,
    val priority: Int = 0,
    val hops: List<String> = emptyList(),
    @SerialName("min_hops") val minHops: Int = 0,
    val ssid: List<String> = emptyList(),
    val mcc: List<String> = emptyList(),
    val mnc: List<String> = emptyList(),
)

/** 链路管理整体状态（GET /api/v1/chain 返回）。 */
@Immutable
@Serializable
data class ChainStatus(
    val management: ChainSelection = ChainSelection(),
    val chains: List<ChainSummary> = emptyList(),
    val config: Chains = Chains(),
    @SerialName("fallback_chain") val fallbackChain: String = "direct",
    @SerialName("min_hops") val minHops: Int = 2,
    val enabled: Boolean = false,
    @SerialName("proxy_enabled") val proxyEnabled: Boolean = false,
)
