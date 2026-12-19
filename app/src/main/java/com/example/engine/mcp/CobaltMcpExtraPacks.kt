package com.example.engine.mcp

import com.example.data.local.CraftRepository
import com.example.engine.McpHostBridge
import com.example.engine.McpToolSpec

data class ExtraToolRegistry(
    val tools: List<McpPackTool>,
    val byName: Map<String, McpPackTool>,
    val specs: List<McpToolSpec>,
    val categories: Map<String, Int>,
    val categoryByName: Map<String, String>
)

object CobaltMcpExtraPacks {
    fun build(
        host: McpHostBridge,
        craftRepository: CraftRepository? = null,
        coreSpecsProvider: () -> List<McpToolSpec>
    ): ExtraToolRegistry {
        lateinit var allTools: List<McpPackTool>
        val catalogProvider: () -> List<Pair<String, McpToolSpec>> = {
            val core = coreSpecsProvider().map { "core" to it }
            val extra = allTools.map { it.category to it.spec }
            core + extra
        }

        allTools = buildList {
            addAll(CobaltMcpDomPack.build(host))
            addAll(CobaltMcpSeoA11yPack.build(host))
            addAll(CobaltMcpSecurityPack.build(host))
            addAll(CobaltMcpPerfMediaPack.build(host))
            addAll(CobaltMcpNetApiPack.build(host))
            addAll(CobaltMcpDataTextPack.build())
            addAll(CobaltMcpUrlNetMathPack.build())
            addAll(CobaltMcpScrapeExtractPack.build(host))
            addAll(CobaltMcpAutomationPack.build(host))
            addAll(CobaltMcpWorkspacePack.build(host, catalogProvider))
            addAll(CobaltMcpCraftPack.build(host, craftRepository))
        }

        val byName = linkedMapOf<String, McpPackTool>()
        val categories = linkedMapOf<String, Int>()
        val categoryByName = linkedMapOf<String, String>()
        allTools.forEach { t ->
            byName[t.spec.name] = t
            categories[t.category] = (categories[t.category] ?: 0) + 1
            categoryByName[t.spec.name] = t.category
        }

        return ExtraToolRegistry(
            tools = allTools,
            byName = byName,
            specs = allTools.map { it.spec },
            categories = categories,
            categoryByName = categoryByName
        )
    }
}
