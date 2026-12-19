package com.example.engine.mcp

import android.graphics.BitmapFactory
import android.util.Base64
import com.example.data.local.CraftRepository
import com.example.data.local.toJson
import com.example.data.model.CraftEvidenceKinds
import com.example.engine.McpHostBridge
import com.example.engine.craft.CraftBlueprintJs
import com.example.engine.craft.CraftDiffEngine
import com.example.engine.craft.CraftFileInspector
import com.example.engine.craft.CraftJsApiAnalyzer
import com.example.engine.craft.CraftStudioEngine
import org.json.JSONArray
import org.json.JSONObject

object CobaltMcpCraftPack {
    private fun noRepoError() = mcpErr("CraftRepository is not attached in this runtime context.")

    fun build(
        host: McpHostBridge,
        repo: CraftRepository?
    ): List<McpPackTool> = McpPackBuilder("craft_studio").apply {

        // --- 1. Projects, Stages & Briefs ---
        tool(
            "craft_project_create",
            "Create a local Craft Studio project (Study -> Build -> Check -> Ready) with starter checklist.",
            reqSchema(
                "name" to mcpProp("string", "Project name"),
                "targetUrl" to mcpProp("string", "Target website URL"),
                "brief" to mcpProp("string", "Optional goal / recreation brief"),
                "stage" to mcpProp("string", "STUDY | BUILD | CHECK | READY (default STUDY)"),
                required = listOf("name")
            )
        ) { a ->
            val r = repo ?: return@tool noRepoError()
            val p = r.createProject(
                name = a.optString("name"),
                targetUrl = a.optString("targetUrl"),
                brief = a.optString("brief"),
                stage = a.optString("stage", "STUDY")
            )
            mcpJson(p.toJson())
        }

        tool("craft_project_list", "List all saved local Craft Studio projects.") {
            val r = repo ?: return@tool noRepoError()
            val arr = JSONArray()
            r.listProjects().forEach { arr.put(it.toJson()) }
            mcpJson(JSONObject().put("count", arr.length()).put("projects", arr))
        }

        tool(
            "craft_project_get",
            "Get a Craft Studio project with its checklist and evidence summaries.",
            reqSchema("projectId" to mcpProp("integer", "Project ID"), required = listOf("projectId"))
        ) { a ->
            val r = repo ?: return@tool noRepoError()
            val id = a.optLong("projectId")
            val project = r.getProject(id) ?: return@tool mcpErr("Project #$id not found")
            val evidence = JSONArray().apply { r.listEvidence(id).forEach { put(it.toJson(false)) } }
            val checklist = JSONArray().apply { r.listChecklist(id).forEach { put(it.toJson()) } }
            mcpJson(JSONObject().put("project", project.toJson()).put("checklist", checklist).put("evidence", evidence))
        }

        tool(
            "craft_project_set_stage",
            "Move a Craft Studio project stage between STUDY, BUILD, CHECK, and READY.",
            reqSchema(
                "projectId" to mcpProp("integer", "Project ID"),
                "stage" to mcpProp("string", "STUDY | BUILD | CHECK | READY"),
                required = listOf("projectId", "stage")
            )
        ) { a ->
            val r = repo ?: return@tool noRepoError()
            val id = a.optLong("projectId")
            val ok = r.updateProjectStage(id, a.optString("stage"))
            if (!ok) mcpErr("Project #$id not found") else mcpJson(r.getProject(id)!!.toJson())
        }

        tool(
            "craft_project_update_brief",
            "Update the brief and notes/hypotheses of a Craft Studio project.",
            reqSchema(
                "projectId" to mcpProp("integer", "Project ID"),
                "brief" to mcpProp("string", "Brief text"),
                "notes" to mcpProp("string", "Notes / hypotheses"),
                required = listOf("projectId")
            )
        ) { a ->
            val r = repo ?: return@tool noRepoError()
            val id = a.optLong("projectId")
            val existing = r.getProject(id) ?: return@tool mcpErr("Project #$id not found")
            val brief = if (a.has("brief")) a.optString("brief") else existing.brief
            val notes = if (a.has("notes")) a.optString("notes") else existing.notes
            r.updateProjectBriefAndNotes(id, brief, notes)
            mcpJson(r.getProject(id)!!.toJson())
        }

        tool(
            "craft_project_delete",
            "Delete a Craft Studio project and cascade-delete its local evidence and screenshots.",
            reqSchema("projectId" to mcpProp("integer", "Project ID"), required = listOf("projectId"))
        ) { a ->
            val r = repo ?: return@tool noRepoError()
            val ok = r.deleteProject(a.optLong("projectId"))
            mcpJson(JSONObject().put("deleted", ok), isError = !ok)
        }

        // --- 2. Evidence Locker & Checklists ---
        tool(
            "craft_evidence_add_note",
            "Add a note or hypothesis evidence item to a Craft Studio project.",
            reqSchema(
                "projectId" to mcpProp("integer", "Project ID"),
                "title" to mcpProp("string", "Short title"),
                "content" to mcpProp("string", "Note / hypothesis body"),
                "tags" to mcpProp("string", "Comma-separated tags"),
                required = listOf("projectId", "title", "content")
            )
        ) { a ->
            val r = repo ?: return@tool noRepoError()
            val body = a.optString("content")
            val ev = r.addEvidence(
                projectId = a.optLong("projectId"),
                kind = CraftEvidenceKinds.NOTE,
                title = a.optString("title"),
                summary = body.take(240),
                jsonPayload = JSONObject().put("content", body).toString(),
                tags = a.optString("tags")
            )
            mcpJson(ev.toJson(includePayload = true))
        }

        tool(
            "craft_evidence_list",
            "List saved evidence items for a Craft Studio project.",
            reqSchema(
                "projectId" to mcpProp("integer", "Project ID"),
                "kind" to mcpProp("string", "Optional filter by evidence kind"),
                required = listOf("projectId")
            )
        ) { a ->
            val r = repo ?: return@tool noRepoError()
            val kind = a.optString("kind").uppercase().takeIf { it.isNotBlank() }
            val items = r.listEvidence(a.optLong("projectId")).filter { kind == null || it.kind == kind }
            val arr = JSONArray().apply { items.forEach { put(it.toJson(false)) } }
            mcpJson(JSONObject().put("count", arr.length()).put("evidence", arr))
        }

        tool(
            "craft_evidence_get",
            "Fetch full JSON payload of a specific Craft Studio evidence record.",
            reqSchema("evidenceId" to mcpProp("integer", "Evidence ID"), required = listOf("evidenceId"))
        ) { a ->
            val r = repo ?: return@tool noRepoError()
            val ev = r.getEvidence(a.optLong("evidenceId")) ?: return@tool mcpErr("Evidence not found")
            mcpJson(ev.toJson(includePayload = true))
        }

        tool(
            "craft_evidence_delete",
            "Delete a Craft Studio evidence item and its saved local image if present.",
            reqSchema("evidenceId" to mcpProp("integer", "Evidence ID"), required = listOf("evidenceId"))
        ) { a ->
            val r = repo ?: return@tool noRepoError()
            val ok = r.deleteEvidence(a.optLong("evidenceId"))
            mcpJson(JSONObject().put("deleted", ok), isError = !ok)
        }

        tool(
            "craft_checklist_add",
            "Add a checklist task under a Craft Studio stage.",
            reqSchema(
                "projectId" to mcpProp("integer", "Project ID"),
                "stage" to mcpProp("string", "STUDY | BUILD | CHECK | READY"),
                "label" to mcpProp("string", "Task description"),
                required = listOf("projectId", "label")
            )
        ) { a ->
            val r = repo ?: return@tool noRepoError()
            val item = r.addChecklistItem(a.optLong("projectId"), a.optString("stage", "STUDY"), a.optString("label"))
            mcpJson(item.toJson())
        }

        tool(
            "craft_checklist_toggle",
            "Toggle or set completion status on a Craft Studio checklist item.",
            reqSchema(
                "itemId" to mcpProp("integer", "Checklist item ID"),
                "isDone" to mcpProp("boolean", "Optional explicit boolean"),
                required = listOf("itemId")
            )
        ) { a ->
            val r = repo ?: return@tool noRepoError()
            val explicit = if (a.has("isDone")) a.optBoolean("isDone") else null
            val item = r.toggleChecklistItem(a.optLong("itemId"), explicit) ?: return@tool mcpErr("Checklist item not found")
            mcpJson(item.toJson())
        }

        tool(
            "craft_export_bundle_json",
            "Export a complete Craft Studio project (brief, checklist, evidence payloads) as JSON.",
            reqSchema("projectId" to mcpProp("integer", "Project ID"), required = listOf("projectId"))
        ) { a ->
            val r = repo ?: return@tool noRepoError()
            val bundle = r.exportBundleJson(a.optLong("projectId")) ?: return@tool mcpErr("Project not found")
            mcpJson(bundle)
        }

        tool(
            "craft_export_bundle_markdown",
            "Export a Craft Studio project as a concise Markdown brief for coding agents.",
            reqSchema("projectId" to mcpProp("integer", "Project ID"), required = listOf("projectId"))
        ) { a ->
            val r = repo ?: return@tool noRepoError()
            val md = r.exportBundleMarkdown(a.optLong("projectId")) ?: return@tool mcpErr("Project not found")
            mcpText(md)
        }

        // --- 3. Blueprint & Design Token Study ---
        tool(
            "craft_extract_blueprint",
            "Extract a full Study Blueprint (design tokens, layout regions, headings, components, counts) from the active tab.",
            tabSchema("format" to mcpProp("string", "json | markdown (default json)"))
        ) { a ->
            val bp = CraftStudioEngine.extractFullBlueprint(host, a.optTabId())
            if (a.optString("format").equals("markdown", ignoreCase = true)) {
                mcpText(CraftBlueprintJs.formatBlueprintMarkdown(bp))
            } else {
                mcpJson(bp)
            }
        }

        domTool(host, "craft_extract_design_tokens", "Extract dominant colors, fonts, font sizes, border radii, shadows, and :root CSS variables.") {
            CraftBlueprintJs.buildDesignTokensJs()
        }

        domTool(host, "craft_extract_layout_tree", "Extract semantic layout tree (header, nav, main, section, footer, forms) with geometry.", tabSchema("maxNodes" to mcpProp("integer", "Max nodes (default 50)"))) { a ->
            CraftBlueprintJs.buildLayoutTreeJs(a.optInt("maxNodes", 50))
        }

        domTool(host, "craft_extract_components", "Extract component inventory (buttons, forms, nav links, tables, media counts).") {
            CraftBlueprintJs.buildComponentsJs()
        }

        tool(
            "craft_save_blueprint",
            "Capture the active tab's Study Blueprint and persist it inside a Craft Studio project.",
            tabSchema(
                "projectId" to mcpProp("integer", "Project ID"),
                "title" to mcpProp("string", "Optional custom title"),
                required = listOf("projectId")
            )
        ) { a ->
            val r = repo ?: return@tool noRepoError()
            val ev = CraftStudioEngine.saveBlueprintToProject(host, r, a.optLong("projectId"), a.optTabId(), a.optString("title"))
            mcpJson(ev.toJson(false))
        }

        // --- 4. Responsive Multi-Width Capture ---
        tool(
            "craft_capture_multi_width",
            "Capture responsive layout metrics and screenshots across mobile (390), tablet (768), and desktop (1280) widths.",
            tabSchema(
                "projectId" to mcpProp("integer", "Optional project ID to save screenshots & metrics"),
                "widths" to mcpProp("array", "Optional array of widths in px (default [390, 768, 1280])")
            )
        ) { a ->
            val widthsArr = a.optJSONArray("widths")
            val widths = if (widthsArr != null && widthsArr.length() > 0) {
                (0 until widthsArr.length()).map { widthsArr.optInt(it, 390) }
            } else listOf(390, 768, 1280)
            val pid = if (a.has("projectId") && a.optLong("projectId") > 0) a.optLong("projectId") else null
            val res = CraftStudioEngine.captureMultiWidth(host, repo, pid, a.optTabId(), widths)
            mcpJson(res)
        }

        domTool(host, "craft_set_viewport_preset", "Temporarily apply a responsive viewport width override (mobile=390, tablet=768, desktop=1280, or custom px).", tabSchema("widthPx" to mcpProp("integer", "Viewport width in px (320-1920)"), required = listOf("widthPx"))) { a ->
            CraftBlueprintJs.buildViewportOverrideJs(a.optInt("widthPx", 390))
        }

        domTool(host, "craft_restore_viewport", "Restore the page viewport after a responsive width override.") {
            CraftBlueprintJs.buildViewportRestoreJs()
        }

        // --- 5. JS Bundle & API Surface Mapper ---
        tool(
            "craft_scan_js_bundles",
            "Scan inline and loaded external JavaScript bundles on the active page to map APIs, GraphQL ops, routes, libs, and source maps.",
            tabSchema(
                "maxExternal" to mcpProp("integer", "Max external bundles to fetch (default 8)"),
                "projectId" to mcpProp("integer", "Optional project ID to save JS_API_MAP evidence")
            )
        ) { a ->
            val report = CraftStudioEngine.scanJsBundles(host, a.optTabId(), a.optInt("maxExternal", 8))
            val pid = a.optLong("projectId", 0L)
            if (pid > 0 && repo != null) {
                val ev = repo.addEvidence(
                    projectId = pid,
                    kind = CraftEvidenceKinds.JS_API_MAP,
                    title = "JS & API Map (${report.optInt("scriptsAnalyzed")} scripts)",
                    summary = "${report.optJSONArray("apiEndpoints")?.length() ?: 0} APIs • ${report.optJSONArray("routes")?.length() ?: 0} routes • ${report.optJSONArray("graphqlOperations")?.length() ?: 0} GQL",
                    jsonPayload = report.toString(),
                    tags = "js,api,routes"
                )
                report.put("evidenceId", ev.id)
            }
            mcpJson(report)
        }

        tool("craft_extract_api_endpoints", "Extract REST/GraphQL/WebSocket endpoints discovered in page scripts.", tabSchema("maxExternal" to mcpProp("integer", "Default 6"))) { a ->
            val report = CraftStudioEngine.scanJsBundles(host, a.optTabId(), a.optInt("maxExternal", 6))
            mcpJson(
                JSONObject()
                    .put("pageUrl", report.optString("pageUrl"))
                    .put("apiEndpoints", report.optJSONArray("apiEndpoints"))
                    .put("graphqlOperations", report.optJSONArray("graphqlOperations"))
                    .put("websockets", report.optJSONArray("websockets"))
            )
        }

        tool("craft_extract_routes", "Extract client-side application routes discovered in loaded JS bundles.", tabSchema("maxExternal" to mcpProp("integer", "Default 6"))) { a ->
            val report = CraftStudioEngine.scanJsBundles(host, a.optTabId(), a.optInt("maxExternal", 6))
            mcpJson(JSONObject().put("pageUrl", report.optString("pageUrl")).put("routes", report.optJSONArray("routes")))
        }

        tool("craft_detect_source_maps", "Check loaded page scripts for sourceMappingURL references.", tabSchema("maxExternal" to mcpProp("integer", "Default 8"))) { a ->
            val report = CraftStudioEngine.scanJsBundles(host, a.optTabId(), a.optInt("maxExternal", 8))
            mcpJson(JSONObject().put("pageUrl", report.optString("pageUrl")).put("sourceMaps", report.optJSONArray("sourceMaps")))
        }

        tool(
            "craft_analyze_script_text",
            "Analyze raw JavaScript source text for API endpoints, routes, GraphQL ops, libraries, and obfuscation hints.",
            reqSchema(
                "code" to mcpProp("string", "JavaScript source code"),
                "name" to mcpProp("string", "Optional script label"),
                required = listOf("code")
            )
        ) { a ->
            mcpJson(CraftJsApiAnalyzer.analyzeScriptText(a.optString("name", "snippet.js"), a.optString("code")))
        }

        // --- 6. Visual & Structural Diff Checker ---
        tool(
            "craft_diff_snapshots",
            "Compare two saved Craft Studio evidence snapshots (structural drift + pixel diff when both have images).",
            reqSchema(
                "baselineId" to mcpProp("integer", "Baseline evidence ID"),
                "candidateId" to mcpProp("integer", "Candidate evidence ID"),
                "saveToProjectId" to mcpProp("integer", "Optional project ID to save DIFF_REPORT"),
                required = listOf("baselineId", "candidateId")
            )
        ) { a ->
            val r = repo ?: return@tool noRepoError()
            val savePid = a.optLong("saveToProjectId", 0L).takeIf { it > 0 }
            mcpJson(CraftStudioEngine.diffEvidenceItems(r, a.optLong("baselineId"), a.optLong("candidateId"), savePid))
        }

        tool(
            "craft_diff_live_vs_snapshot",
            "Compare the active browser tab against a saved Craft Studio baseline snapshot.",
            tabSchema(
                "baselineId" to mcpProp("integer", "Baseline evidence ID"),
                required = listOf("baselineId")
            )
        ) { a ->
            val r = repo ?: return@tool noRepoError()
            mcpJson(CraftStudioEngine.diffLiveVsEvidence(host, r, a.optLong("baselineId"), a.optTabId()))
        }

        tool(
            "craft_diff_images_base64",
            "Compute perceptual pixel diff percentage and changed regions between two base64-encoded images.",
            reqSchema(
                "baselineBase64" to mcpProp("string", "Base64 baseline image"),
                "candidateBase64" to mcpProp("string", "Base64 candidate image"),
                required = listOf("baselineBase64", "candidateBase64")
            )
        ) { a ->
            val bBytes = runCatching { Base64.decode(a.optString("baselineBase64"), Base64.DEFAULT) }.getOrNull()
                ?: return@tool mcpErr("Invalid baselineBase64")
            val cBytes = runCatching { Base64.decode(a.optString("candidateBase64"), Base64.DEFAULT) }.getOrNull()
                ?: return@tool mcpErr("Invalid candidateBase64")
            val bBmp = BitmapFactory.decodeByteArray(bBytes, 0, bBytes.size) ?: return@tool mcpErr("Cannot decode baseline image")
            val cBmp = BitmapFactory.decodeByteArray(cBytes, 0, cBytes.size) ?: return@tool mcpErr("Cannot decode candidate image")
            val res = CraftDiffEngine.diffBitmaps(bBmp, cBmp)
            res.diffBitmap.recycle()
            bBmp.recycle()
            cBmp.recycle()
            mcpJson(res.report)
        }

        tool(
            "craft_parity_score",
            "Calculate structural & accessibility parity score (0-100) between two JSON snapshot metric objects.",
            reqSchema(
                "baseline" to mcpProp("object", "Baseline metrics JSON"),
                "candidate" to mcpProp("object", "Candidate metrics JSON"),
                required = listOf("baseline", "candidate")
            )
        ) { a ->
            val b = a.optJSONObject("baseline") ?: JSONObject()
            val c = a.optJSONObject("candidate") ?: JSONObject()
            mcpJson(CraftDiffEngine.diffSnapshotsJson(b, c))
        }

        // --- 7. File, APK/ZIP & PCAP Inspection ---
        tool(
            "craft_inspect_base64_file",
            "Inspect any base64-encoded file (magic bytes, SHA-256, entropy, strings, ZIP/APK tree, PCAP packets, or JS APIs).",
            reqSchema(
                "base64" to mcpProp("string", "Base64 file content"),
                "fileName" to mcpProp("string", "Filename hint (e.g. app.apk, trace.pcap, bundle.js)"),
                required = listOf("base64")
            )
        ) { a ->
            val bytes = runCatching { Base64.decode(a.optString("base64"), Base64.DEFAULT) }.getOrNull()
                ?: return@tool mcpErr("Invalid base64 input")
            mcpJson(CraftFileInspector.inspectBytes(a.optString("fileName", "file.bin"), bytes))
        }

        tool(
            "craft_detect_magic_bytes",
            "Identify a file format from its base64 header bytes.",
            reqSchema("base64" to mcpProp("string", "Base64 bytes"), required = listOf("base64"))
        ) { a ->
            val bytes = runCatching { Base64.decode(a.optString("base64"), Base64.DEFAULT) }.getOrNull()
                ?: return@tool mcpErr("Invalid base64 input")
            mcpJson(CraftFileInspector.detectMagicBytes(bytes))
        }

        tool(
            "craft_compute_entropy",
            "Compute Shannon byte entropy (0.0-8.0 bits/byte) to detect compressed, encrypted, or packed data.",
            reqSchema("base64" to mcpProp("string", "Base64 bytes"), required = listOf("base64"))
        ) { a ->
            val bytes = runCatching { Base64.decode(a.optString("base64"), Base64.DEFAULT) }.getOrNull()
                ?: return@tool mcpErr("Invalid base64 input")
            mcpJson(CraftFileInspector.computeEntropy(bytes))
        }

        tool(
            "craft_extract_binary_strings",
            "Extract unique printable ASCII strings from base64 binary data.",
            reqSchema(
                "base64" to mcpProp("string", "Base64 bytes"),
                "minLen" to mcpProp("integer", "Minimum string length (default 4)"),
                "limit" to mcpProp("integer", "Max strings (default 120)"),
                required = listOf("base64")
            )
        ) { a ->
            val bytes = runCatching { Base64.decode(a.optString("base64"), Base64.DEFAULT) }.getOrNull()
                ?: return@tool mcpErr("Invalid base64 input")
            val strings = CraftFileInspector.extractPrintableStrings(bytes, a.optInt("minLen", 4), a.optInt("limit", 120))
            mcpJson(JSONObject().put("count", strings.length()).put("strings", strings))
        }

        tool(
            "craft_parse_pcap_header",
            "Parse classic libpcap packet capture headers and summarize IPv4/TCP/UDP/ICMP frames.",
            reqSchema(
                "base64" to mcpProp("string", "Base64 .pcap bytes"),
                "maxPackets" to mcpProp("integer", "Max packets to list (default 50)"),
                required = listOf("base64")
            )
        ) { a ->
            val bytes = runCatching { Base64.decode(a.optString("base64"), Base64.DEFAULT) }.getOrNull()
                ?: return@tool mcpErr("Invalid base64 input")
            mcpJson(CraftFileInspector.parsePcap(bytes, a.optInt("maxPackets", 50)))
        }

        tool(
            "craft_inspect_apk_zip_base64",
            "Inspect a ZIP, JAR, or APK archive structure (entries, dex count, ABIs, manifest presence, compression ratio).",
            reqSchema(
                "base64" to mcpProp("string", "Base64 ZIP/APK bytes"),
                "limit" to mcpProp("integer", "Max entries listed (default 200)"),
                required = listOf("base64")
            )
        ) { a ->
            val bytes = runCatching { Base64.decode(a.optString("base64"), Base64.DEFAULT) }.getOrNull()
                ?: return@tool mcpErr("Invalid base64 input")
            mcpJson(CraftFileInspector.inspectZipOrApk(bytes, a.optInt("limit", 200)))
        }
    }.build()
}
