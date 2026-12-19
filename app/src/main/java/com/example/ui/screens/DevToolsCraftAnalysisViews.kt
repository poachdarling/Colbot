package com.example.ui.screens

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.data.model.CraftEvidenceEntity
import com.example.data.model.CraftProjectEntity
import com.example.ui.BrowserViewModel
import com.example.ui.theme.CobaltDanger
import com.example.ui.theme.CobaltSuccess
import org.json.JSONObject
import java.io.File

@Composable
fun CraftJsApiView(
    selectedProject: CraftProjectEntity?,
    report: JSONObject?,
    isBusy: Boolean,
    context: Context,
    viewModel: BrowserViewModel,
    onScan: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("JS Bundle & API Surface Mapper", style = MaterialTheme.typography.titleSmall)
            Text(
                "Scans inline and external page scripts for REST/GraphQL/WebSocket endpoints, client routes, frameworks, and source maps.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = onScan,
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("craft_scan_js_btn")
            ) {
                Text(if (selectedProject != null) "Scan & Save JS/API Map" else "Scan Loaded Scripts")
            }
            if (report != null) {
                val apis = report.optJSONArray("apiEndpoints")
                val routes = report.optJSONArray("routes")
                val gql = report.optJSONArray("graphqlOperations")
                val maps = report.optJSONArray("sourceMaps")
                val libs = report.optJSONArray("libraries")
                Text(
                    "Scripts: ${report.optInt("scriptsAnalyzed")} • APIs: ${apis?.length() ?: 0} • Routes: ${routes?.length() ?: 0} • GQL: ${gql?.length() ?: 0} • Maps: ${maps?.length() ?: 0}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedButton(
                    onClick = { copyToClipboard(context, viewModel, "JS API Map", report.toString(2)) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) { Text("Copy Full Report JSON") }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val summary = buildString {
                        if (libs != null && libs.length() > 0) appendLine("Libraries: $libs")
                        if (apis != null && apis.length() > 0) appendLine("\nAPIs:\n${(0 until apis.length().coerceAtMost(20)).joinToString("\n") { "  • " + apis.optString(it) }}")
                        if (routes != null && routes.length() > 0) appendLine("\nRoutes:\n${(0 until routes.length().coerceAtMost(20)).joinToString("\n") { "  • " + routes.optString(it) }}")
                        if (gql != null && gql.length() > 0) appendLine("\nGraphQL:\n${(0 until gql.length().coerceAtMost(15)).joinToString("\n") { "  • " + gql.optString(it) }}")
                        if (maps != null && maps.length() > 0) appendLine("\nSource Maps:\n${(0 until maps.length()).joinToString("\n") { "  • " + maps.optString(it) }}")
                    }.ifBlank { report.toString(2).take(2500) }
                    Text(
                        summary.take(4000),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun CraftDiffView(
    selectedProject: CraftProjectEntity?,
    evidence: List<CraftEvidenceEntity>,
    diffReport: JSONObject?,
    isBusy: Boolean,
    onDiffTwo: (Long, Long) -> Unit,
    onDiffLive: (Long) -> Unit
) {
    val comparable = remember(evidence) {
        evidence.filter { it.kind in setOf("BLUEPRINT", "MULTI_WIDTH", "SCREENSHOT", "DOM_SNAPSHOT") }
    }
    var baselineId by remember(comparable) { mutableStateOf(comparable.firstOrNull()?.id) }
    var candidateId by remember(comparable) { mutableStateOf(comparable.getOrNull(1)?.id) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Visual & Structural Diff Checker", style = MaterialTheme.typography.titleSmall)
            if (comparable.isEmpty()) {
                Text(
                    "Capture at least one Blueprint or Multi-Width snapshot in ${selectedProject?.name ?: "a project"} to compare changes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text("Baseline Snapshot", style = MaterialTheme.typography.labelSmall)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    comparable.forEach { ev ->
                        FilterChip(
                            selected = baselineId == ev.id,
                            onClick = { baselineId = ev.id },
                            label = { Text("#${ev.id} ${ev.title.take(18)}", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                if (comparable.size >= 2) {
                    Text("Candidate Snapshot", style = MaterialTheme.typography.labelSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        comparable.forEach { ev ->
                            FilterChip(
                                selected = candidateId == ev.id,
                                onClick = { candidateId = ev.id },
                                label = { Text("#${ev.id} ${ev.title.take(18)}", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { baselineId?.let(onDiffLive) },
                        enabled = !isBusy && baselineId != null,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("craft_diff_live_btn")
                    ) { Text("Diff vs Live") }
                    OutlinedButton(
                        onClick = {
                            val b = baselineId; val c = candidateId
                            if (b != null && c != null) onDiffTwo(b, c)
                        },
                        enabled = !isBusy && baselineId != null && candidateId != null && baselineId != candidateId,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("craft_diff_two_btn")
                    ) { Text("Compare Two") }
                }
            }

            if (diffReport != null) {
                val structural = diffReport.optJSONObject("structural")
                val visual = diffReport.optJSONObject("visual")
                val parity = structural?.optDouble("parityScore", 100.0) ?: 100.0
                Text(
                    "Parity Score: $parity/100" + (visual?.let { " • Pixel Diff: ${it.optDouble("diffPercent")}%" } ?: ""),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (parity >= 80.0) CobaltSuccess else CobaltDanger
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        diffReport.toString(2).take(3500),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.padding(10.dp)
                    )
                }
                val savedDiffId = diffReport.optLong("evidenceId", 0L)
                val savedDiffImg = evidence.firstOrNull { it.id == savedDiffId }?.imagePath
                savedDiffImg?.takeIf { File(it).exists() }?.let { path ->
                    val bmp = remember(path) { BitmapFactory.decodeFile(path)?.asImageBitmap() }
                    bmp?.let {
                        Image(
                            bitmap = it,
                            contentDescription = "Visual Diff Highlight Heatmap",
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CraftFileInspectorView(
    selectedProject: CraftProjectEntity?,
    report: JSONObject?,
    isBusy: Boolean,
    context: Context,
    viewModel: BrowserViewModel,
    onInspectUri: (Uri) -> Unit
) {
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) onInspectUri(uri)
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Zero-Permission File & Package Inspector", style = MaterialTheme.typography.titleSmall)
            Text(
                "Pick any local file (.apk, .zip, .jar, .pcap, .js, .json, .db) via Android's document picker. Inspects magic bytes, SHA-256, entropy, strings, archive tree, or packet headers.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = { filePicker.launch(arrayOf("*/*")) },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("craft_pick_file_btn")
            ) {
                Text(if (selectedProject != null) "Pick & Inspect File (Auto-Save)" else "Pick & Inspect File")
            }
            if (report != null) {
                val magic = report.optJSONObject("magic")
                val ent = report.optJSONObject("entropy")
                Text(
                    "${report.optString("fileName")} • ${magic?.optString("type")} • ${report.optInt("sizeBytes")} B • entropy ${ent?.optDouble("entropy")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedButton(
                    onClick = { copyToClipboard(context, viewModel, "File Report", report.toString(2)) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) { Text("Copy File Report JSON") }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        report.toString(2).take(4500),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}
