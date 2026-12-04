package com.fanjv.netproxy.feature.chain.data

import com.fanjv.netproxy.core.api.ModuleApiClient
import com.fanjv.netproxy.feature.chain.model.ChainStatus
import com.fanjv.netproxy.feature.chain.model.Chains
import kotlinx.serialization.json.*

/** 链路管理的读取、保存与切换入口。 */
internal class ChainRepository(
    private val client: ModuleApiClient,
) {
    suspend fun status(): ChainStatus = client.read("/chain")

    suspend fun save(chains: Chains): ChainStatus {
        val body = client.json.encodeToJsonElement(chains).jsonObject
        return client.put("/chain", body).data.let {
            client.json.decodeFromJsonElement(ChainStatus.serializer(), it)
        }
    }

    suspend fun select(name: String): ChainStatus =
        client.post("/chain/select", buildJsonObject { put("name", name) }, mutation = false)
            .data.let { client.json.decodeFromJsonElement(ChainStatus.serializer(), it) }

    suspend fun toggle(enabled: Boolean): ChainStatus =
        client.post("/chain/toggle", buildJsonObject { put("enabled", enabled) }, mutation = false)
            .data.let { client.json.decodeFromJsonElement(ChainStatus.serializer(), it) }
}
