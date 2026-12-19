package com.example.engine.mcp

import com.example.engine.McpContentBlock
import com.example.engine.McpHostBridge
import com.example.engine.McpToolOutput
import com.example.engine.McpToolSpec
import org.json.JSONArray
import org.json.JSONObject

data class McpPackTool(
    val spec: McpToolSpec,
    val category: String,
    val handler: suspend (JSONObject) -> McpToolOutput
)

internal fun mcpText(text: String, isError: Boolean = false): McpToolOutput =
    McpToolOutput(listOf(McpContentBlock.Text(text)), isError)

internal fun mcpJson(obj: JSONObject, isError: Boolean = false): McpToolOutput =
    mcpText(obj.toString(2), isError)

internal fun mcpJson(arr: JSONArray): McpToolOutput =
    mcpText(arr.toString(2), false)

internal fun mcpErr(msg: String): McpToolOutput =
    mcpText(JSONObject().put("ok", false).put("error", msg).toString(), isError = true)

internal fun mcpProp(type: String, desc: String): JSONObject =
    JSONObject().put("type", type).put("description", desc)

internal fun mcpSchema(
    props: JSONObject = JSONObject(),
    required: List<String> = emptyList()
): JSONObject = JSONObject().apply {
    put("type", "object")
    put("properties", props)
    if (required.isNotEmpty()) put("required", JSONArray(required))
}

internal fun tabSchema(vararg extra: Pair<String, JSONObject>, required: List<String> = emptyList()): JSONObject {
    val props = JSONObject().put("tabId", mcpProp("string", "Target tabId (defaults to active tab)"))
    extra.forEach { (k, v) -> props.put(k, v) }
    return mcpSchema(props, required)
}

internal fun reqSchema(vararg extra: Pair<String, JSONObject>, required: List<String> = emptyList()): JSONObject {
    val props = JSONObject()
    extra.forEach { (k, v) -> props.put(k, v) }
    return mcpSchema(props, required)
}

internal fun JSONObject.optTabId(): String? =
    optString("tabId").takeIf { it.isNotBlank() && it != "null" }

internal fun jsQ(value: String): String = JSONObject.quote(value)

internal fun unquoteJs(raw: String): String {
    val t = raw.trim()
    if (t == "null" || t == "undefined") return ""
    return runCatching { JSONArray("[$t]").getString(0) }.getOrDefault(t)
}

internal suspend fun McpHostBridge.evalUnquoted(tabId: String?, js: String): String =
    unquoteJs(evalJs(tabId, js))

internal class McpPackBuilder(private val category: String) {
    private val tools = mutableListOf<McpPackTool>()

    fun tool(
        name: String,
        description: String,
        inputSchema: JSONObject = mcpSchema(),
        handler: suspend (JSONObject) -> McpToolOutput
    ) {
        tools.add(McpPackTool(McpToolSpec(name, description, inputSchema), category, handler))
    }

    fun domTool(
        host: McpHostBridge,
        name: String,
        description: String,
        inputSchema: JSONObject = tabSchema(),
        jsBuilder: (JSONObject) -> String
    ) {
        tool(name, description, inputSchema) { args ->
            val js = jsBuilder(args)
            val res = host.evalUnquoted(args.optTabId(), js)
            mcpText(res.ifBlank { "{}" })
        }
    }

    fun build(): List<McpPackTool> = tools
}
