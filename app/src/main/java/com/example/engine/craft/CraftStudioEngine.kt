package com.example.engine.craft

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.example.data.local.CraftRepository
import com.example.data.model.CraftEvidenceEntity
import com.example.data.model.CraftEvidenceKinds
import com.example.engine.McpHostBridge
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

object CraftStudioEngine {

    suspend fun extractFullBlueprint(host: McpHostBridge, tabId: String? = null): JSONObject {
        val raw = host.evalUnquotedSafe(tabId, CraftBlueprintJs.buildFullBlueprintJs())
        return runCatching { JSONObject(raw) }.getOrElse {
            JSONObject().put("error", "Failed to parse blueprint JSON").put("raw", raw.take(1000))
        }
    }

    suspend fun saveBlueprintToProject(
        host: McpHostBridge,
        repo: CraftRepository,
        projectId: Long,
        tabId: String? = null,
        title: String? = null
    ): CraftEvidenceEntity {
        val bp = extractFullBlueprint(host, tabId)
        val pageTitle = bp.optString("title").ifBlank { bp.optString("url", "Page") }
        val counts = bp.optJSONObject("counts")
        val summary = if (counts != null) {
            "${counts.optInt("domNodes")} nodes • ${counts.optInt("links")} links • ${counts.optInt("buttons")} buttons • ${counts.optInt("images")} imgs"
        } else {
            bp.optString("url")
        }
        return repo.addEvidence(
            projectId = projectId,
            kind = CraftEvidenceKinds.BLUEPRINT,
            title = title?.takeIf { it.isNotBlank() } ?: "Blueprint: $pageTitle",
            summary = summary,
            jsonPayload = bp.toString()
        )
    }

    suspend fun scanJsBundles(
        host: McpHostBridge,
        tabId: String? = null,
        maxExternal: Int = 8
    ): JSONObject {
        val listRaw = host.evalUnquotedSafe(tabId, CraftBlueprintJs.buildScriptListJs())
        val listJson = runCatching { JSONObject(listRaw) }.getOrElse { return JSONObject().put("error", "Failed to inspect scripts") }
        val pageUrl = listJson.optString("pageUrl")
        val ext = listJson.optJSONArray("externalScripts") ?: JSONArray()
        val inline = listJson.optJSONArray("inlineScripts") ?: JSONArray()

        val reports = mutableListOf<JSONObject>()
        for (i in 0 until inline.length()) {
            val code = inline.optString(i)
            if (code.isNotBlank()) {
                reports.add(CraftJsApiAnalyzer.analyzeScriptText("inline#$i", code))
            }
        }
        val fetchCount = maxExternal.coerceIn(0, 12).coerceAtMost(ext.length())
        for (i in 0 until fetchCount) {
            val url = ext.optString(i)
            if (url.isBlank()) continue
            val fetchRes = host.httpFetch(url, "GET", null, null, 250_000)
            val body = fetchRes.optString("body")
            if (body.isNotBlank()) {
                reports.add(CraftJsApiAnalyzer.analyzeScriptText(url, body))
            }
        }
        return CraftJsApiAnalyzer.mergeBundleReports(pageUrl, reports)
    }

    suspend fun captureMultiWidth(
        host: McpHostBridge,
        repo: CraftRepository?,
        projectId: Long?,
        tabId: String? = null,
        widths: List<Int> = listOf(390, 768, 1280)
    ): JSONObject {
        val safeWidths = widths.map { it.coerceIn(320, 1920) }.distinct().take(5)
        val captures = JSONArray()
        try {
            for (w in safeWidths) {
                host.evalUnquotedSafe(tabId, CraftBlueprintJs.buildViewportOverrideJs(w))
                delay(220)
                val metricsRaw = host.evalUnquotedSafe(tabId, CraftBlueprintJs.buildSnapshotMetricsJs())
                val metrics = runCatching { JSONObject(metricsRaw) }.getOrDefault(JSONObject())
                val shot = host.captureScreenshot(
                    tabId = tabId,
                    selector = null,
                    fullPage = false,
                    maxWidth = 720,
                    quality = 80,
                    format = "jpeg",
                    annotateInteractive = false
                )
                var imagePath: String? = null
                if (shot.ok && shot.base64.isNotBlank() && repo != null && projectId != null) {
                    val bytes = runCatching { Base64.decode(shot.base64, Base64.DEFAULT) }.getOrNull()
                    if (bytes != null) imagePath = repo.saveImageBytes(bytes, "jpg")
                }
                val entry = JSONObject()
                    .put("targetWidthPx", w)
                    .put("metrics", metrics)
                    .put("screenshotOk", shot.ok)
                    .put("screenshotWidth", shot.width)
                    .put("screenshotHeight", shot.height)
                    .put("hasSavedImage", imagePath != null)
                if (repo != null && projectId != null) {
                    val overflow = metrics.optBoolean("horizontalOverflow", false)
                    val ev = repo.addEvidence(
                        projectId = projectId,
                        kind = CraftEvidenceKinds.MULTI_WIDTH,
                        title = "Viewport ${w}px (${metrics.optString("title", "Page").take(40)})",
                        summary = "${metrics.optInt("domNodes")} nodes • overflow=${if (overflow) "YES" else "no"}",
                        jsonPayload = entry.toString(),
                        imagePath = imagePath,
                        widthPx = w,
                        tags = "multi-width,${w}px"
                    )
                    entry.put("evidenceId", ev.id)
                }
                captures.put(entry)
            }
        } finally {
            runCatching { host.evalUnquotedSafe(tabId, CraftBlueprintJs.buildViewportRestoreJs()) }
        }
        return JSONObject()
            .put("widthsCaptured", safeWidths.size)
            .put("restoredViewport", true)
            .put("captures", captures)
    }

    suspend fun diffEvidenceItems(
        repo: CraftRepository,
        baselineId: Long,
        candidateId: Long,
        saveToProjectId: Long? = null
    ): JSONObject {
        val base = repo.getEvidence(baselineId) ?: return JSONObject().put("error", "Baseline evidence #$baselineId not found")
        val cand = repo.getEvidence(candidateId) ?: return JSONObject().put("error", "Candidate evidence #$candidateId not found")

        val baseJson = runCatching { JSONObject(base.jsonPayload) }.getOrDefault(JSONObject())
        val candJson = runCatching { JSONObject(cand.jsonPayload) }.getOrDefault(JSONObject())
        val structural = CraftDiffEngine.diffSnapshotsJson(baseJson, candJson)

        val result = JSONObject()
            .put("baselineId", baselineId)
            .put("candidateId", candidateId)
            .put("baselineTitle", base.title)
            .put("candidateTitle", cand.title)
            .put("structural", structural)

        var diffImagePath: String? = null
        val baseBmp = repo.loadBitmap(base.imagePath)
        val candBmp = repo.loadBitmap(cand.imagePath)
        if (baseBmp != null && candBmp != null) {
            val px = CraftDiffEngine.diffBitmaps(baseBmp, candBmp)
            result.put("visual", px.report)
            if (saveToProjectId != null) {
                diffImagePath = repo.saveBitmap(px.diffBitmap, Bitmap.CompressFormat.PNG, 92)
            }
            px.diffBitmap.recycle()
            baseBmp.recycle()
            candBmp.recycle()
        }

        if (saveToProjectId != null) {
            val visualSummary = result.optJSONObject("visual")?.let { "pixel diff ${it.optDouble("diffPercent")}%" } ?: "structural only"
            val ev = repo.addEvidence(
                projectId = saveToProjectId,
                kind = CraftEvidenceKinds.DIFF_REPORT,
                title = "Diff #${baselineId} vs #${candidateId}",
                summary = "parity ${structural.optDouble("parityScore")}/100 • $visualSummary",
                jsonPayload = result.toString(),
                imagePath = diffImagePath,
                tags = "diff,check"
            )
            result.put("evidenceId", ev.id)
        }
        return result
    }

    suspend fun diffLiveVsEvidence(
        host: McpHostBridge,
        repo: CraftRepository,
        baselineId: Long,
        tabId: String? = null
    ): JSONObject {
        val base = repo.getEvidence(baselineId) ?: return JSONObject().put("error", "Baseline evidence #$baselineId not found")
        val baseJson = runCatching { JSONObject(base.jsonPayload) }.getOrDefault(JSONObject())
        val liveRaw = host.evalUnquotedSafe(tabId, CraftBlueprintJs.buildSnapshotMetricsJs())
        val liveJson = runCatching { JSONObject(liveRaw) }.getOrDefault(JSONObject())
        val structural = CraftDiffEngine.diffSnapshotsJson(baseJson, liveJson)
        val out = JSONObject()
            .put("baselineId", baselineId)
            .put("baselineTitle", base.title)
            .put("liveUrl", liveJson.optString("url"))
            .put("structural", structural)

        val baseBmp = repo.loadBitmap(base.imagePath)
        if (baseBmp != null) {
            val shot = host.captureScreenshot(tabId, null, false, 720, 80, "jpeg", false)
            if (shot.ok && shot.base64.isNotBlank()) {
                val bytes = runCatching { Base64.decode(shot.base64, Base64.DEFAULT) }.getOrNull()
                val liveBmp = bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                if (liveBmp != null) {
                    val px = CraftDiffEngine.diffBitmaps(baseBmp, liveBmp)
                    out.put("visual", px.report)
                    px.diffBitmap.recycle()
                    liveBmp.recycle()
                }
            }
            baseBmp.recycle()
        }
        return out
    }

    fun inspectFileUri(context: Context, uri: Uri): JSONObject =
        CraftFileInspector.inspectUri(context, uri)

    private suspend fun McpHostBridge.evalUnquotedSafe(tabId: String?, js: String): String {
        val raw = evalJs(tabId, js).trim()
        if (raw == "null" || raw == "undefined") return ""
        return runCatching { JSONArray("[$raw]").getString(0) }.getOrDefault(raw)
    }
}
