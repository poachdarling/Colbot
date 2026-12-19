package com.example.ui.screens

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CraftChecklistEntity
import com.example.data.model.CraftEvidenceEntity
import com.example.data.model.CraftProjectEntity
import com.example.data.model.CraftStages
import com.example.ui.BrowserViewModel
import com.example.ui.theme.CobaltDanger
import com.example.ui.theme.CobaltIcons
import com.example.ui.theme.CobaltSuccess
import org.json.JSONObject
import java.io.File

private val CRAFT_MODES = listOf("Projects", "Blueprint", "Width", "JS/API", "Diff", "File")

@Composable
fun DevToolsCraftStudioTab(
    activeTabUrl: String,
    activeTabTitle: String,
    context: Context,
    viewModel: BrowserViewModel,
    modifier: Modifier = Modifier
) {
    val projects by viewModel.craftProjects.collectAsStateWithLifecycle()
    var selectedProjectId by remember { mutableStateOf<Long?>(null) }
    var selectedMode by remember { mutableStateOf(0) }
    var isBusy by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("") }

    var blueprintJson by remember { mutableStateOf<JSONObject?>(null) }
    var blueprintMd by remember { mutableStateOf("") }
    var multiWidthJson by remember { mutableStateOf<JSONObject?>(null) }
    var jsApiJson by remember { mutableStateOf<JSONObject?>(null) }
    var diffJson by remember { mutableStateOf<JSONObject?>(null) }
    var fileReportJson by remember { mutableStateOf<JSONObject?>(null) }

    LaunchedEffect(projects) {
        if (selectedProjectId == null || projects.none { it.id == selectedProjectId }) {
            selectedProjectId = projects.firstOrNull()?.id
        }
    }
    val selectedProject = projects.firstOrNull { it.id == selectedProjectId }
    val evidenceFlow = remember(selectedProjectId) {
        selectedProjectId?.let { viewModel.observeCraftEvidence(it) }
    }
    val checklistFlow = remember(selectedProjectId) {
        selectedProjectId?.let { viewModel.observeCraftChecklist(it) }
    }
    val evidence by (evidenceFlow?.collectAsStateWithLifecycle(initialValue = emptyList())
        ?: remember { mutableStateOf(emptyList<CraftEvidenceEntity>()) })
    val checklist by (checklistFlow?.collectAsStateWithLifecycle(initialValue = emptyList())
        ?: remember { mutableStateOf(emptyList<CraftChecklistEntity>()) })

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header + Active Mode Chips
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Cobalt Craft Studio", style = MaterialTheme.typography.titleSmall)
                        Text(
                            selectedProject?.let { "${it.name} • ${it.stage} • ${evidence.size} evidence" }
                                ?: "Study → Build → Check • local-only • MCP ready",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (selectedProject != null) {
                        OutlinedButton(
                            onClick = {
                                viewModel.exportCraftBundle(selectedProject.id, markdown = true) { md ->
                                    copyToClipboard(context, viewModel, "Craft Bundle MD", md)
                                    statusText = "Copied Markdown bundle (${md.length} chars)"
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("craft_export_md_btn")
                        ) {
                            Icon(CobaltIcons.ContentCopy, contentDescription = "Export Markdown Bundle", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Export", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                if (isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                if (statusText.isNotBlank()) {
                    Text(statusText, style = MaterialTheme.typography.labelSmall, color = CobaltSuccess)
                }
            }
        }

        // Sub-mode pills
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CRAFT_MODES.forEachIndexed { idx, label ->
                FilterChip(
                    selected = selectedMode == idx,
                    onClick = { selectedMode = idx },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("craft_mode_${label.lowercase().replace('/', '_')}")
                )
            }
        }

        when (selectedMode) {
            0 -> CraftProjectsAndEvidenceView(
                projects = projects,
                selectedProject = selectedProject,
                evidence = evidence,
                checklist = checklist,
                activeTabUrl = activeTabUrl,
                activeTabTitle = activeTabTitle,
                context = context,
                viewModel = viewModel,
                onSelectProject = { selectedProjectId = it },
                onStatus = { statusText = it }
            )
            1 -> CraftBlueprintView(
                selectedProject = selectedProject,
                blueprintJson = blueprintJson,
                blueprintMd = blueprintMd,
                isBusy = isBusy,
                context = context,
                viewModel = viewModel,
                onCapture = {
                    isBusy = true
                    statusText = "Extracting Study Blueprint..."
                    viewModel.captureCraftBlueprint(selectedProject?.id) { bp, md ->
                        isBusy = false
                        blueprintJson = bp
                        blueprintMd = md
                        statusText = if (bp.has("error")) "Blueprint warning: ${bp.optString("error")}"
                        else if (selectedProject != null) "Blueprint captured & saved to ${selectedProject.name}"
                        else "Blueprint extracted (create a project to save)"
                    }
                }
            )
            2 -> CraftMultiWidthView(
                selectedProject = selectedProject,
                multiWidthJson = multiWidthJson,
                evidence = evidence,
                isBusy = isBusy,
                onCapture = { widths ->
                    isBusy = true
                    statusText = "Stepping viewport across ${widths.joinToString("/")}px..."
                    viewModel.captureCraftMultiWidth(selectedProject?.id, widths) { res ->
                        isBusy = false
                        multiWidthJson = res
                        statusText = "Captured ${res.optInt("widthsCaptured")} widths & restored viewport"
                    }
                }
            )
            3 -> CraftJsApiView(
                selectedProject = selectedProject,
                report = jsApiJson,
                isBusy = isBusy,
                context = context,
                viewModel = viewModel,
                onScan = {
                    isBusy = true
                    statusText = "Scanning inline & external JS bundles..."
                    viewModel.scanCraftJsBundles(selectedProject?.id) { res ->
                        isBusy = false
                        jsApiJson = res
                        statusText = "Scanned ${res.optInt("scriptsAnalyzed")} scripts"
                    }
                }
            )
            4 -> CraftDiffView(
                selectedProject = selectedProject,
                evidence = evidence,
                diffReport = diffJson,
                isBusy = isBusy,
                onDiffTwo = { bId, cId ->
                    isBusy = true
                    viewModel.diffCraftSnapshots(bId, cId, selectedProject?.id) { res ->
                        isBusy = false
                        diffJson = res
                        statusText = "Compared #$bId vs #$cId"
                    }
                },
                onDiffLive = { bId ->
                    isBusy = true
                    viewModel.diffCraftLiveVsSnapshot(bId) { res ->
                        isBusy = false
                        diffJson = res
                        statusText = "Compared live tab vs #$bId"
                    }
                }
            )
            5 -> CraftFileInspectorView(
                selectedProject = selectedProject,
                report = fileReportJson,
                isBusy = isBusy,
                context = context,
                viewModel = viewModel,
                onInspectUri = { uri ->
                    isBusy = true
                    statusText = "Inspecting selected file..."
                    viewModel.inspectCraftFileUri(uri, selectedProject?.id) { res ->
                        isBusy = false
                        fileReportJson = res
                        statusText = if (res.has("error")) res.optString("error")
                        else "Inspected ${res.optString("fileName")}"
                    }
                }
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun CraftProjectsAndEvidenceView(
    projects: List<CraftProjectEntity>,
    selectedProject: CraftProjectEntity?,
    evidence: List<CraftEvidenceEntity>,
    checklist: List<CraftChecklistEntity>,
    activeTabUrl: String,
    activeTabTitle: String,
    context: Context,
    viewModel: BrowserViewModel,
    onSelectProject: (Long) -> Unit,
    onStatus: (String) -> Unit
) {
    var newName by remember { mutableStateOf("") }
    var newTask by remember { mutableStateOf("") }
    var noteTitle by remember { mutableStateOf("") }
    var noteBody by remember { mutableStateOf("") }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("New Study Project", style = MaterialTheme.typography.titleSmall)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(activeTabTitle.take(24).ifBlank { "Project name" }) },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("craft_new_project_input")
                )
                Button(
                    onClick = {
                        val name = newName.trim().ifBlank { activeTabTitle.take(36).ifBlank { "Site Study" } }
                        viewModel.createCraftProject(name, activeTabUrl) { created ->
                            onSelectProject(created.id)
                            newName = ""
                            onStatus("Created '${created.name}'")
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("craft_create_project_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Create Project")
                }
            }

            if (projects.isEmpty()) {
                Text(
                    "No Craft projects yet. Create one above to save blueprints, screenshots, JS/API maps, diffs, and file inspections.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    projects.forEach { p ->
                        FilterChip(
                            selected = selectedProject?.id == p.id,
                            onClick = { onSelectProject(p.id) },
                            label = { Text("${p.name.take(18)} (${p.stage})", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }
    }

    if (selectedProject != null) {
        // Stage switcher + delete
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pipeline Stage", style = MaterialTheme.typography.titleSmall)
                    IconButton(onClick = { viewModel.deleteCraftProject(selectedProject.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete Project", tint = CobaltDanger)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CraftStages.ALL.forEach { stage ->
                        FilterChip(
                            selected = selectedProject.stage == stage,
                            onClick = { viewModel.setCraftProjectStage(selectedProject.id, stage) },
                            label = { Text(stage, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                if (selectedProject.targetUrl.isNotBlank()) {
                    Text(
                        selectedProject.targetUrl,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Checklist
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Checklist (${checklist.count { it.isDone }}/${checklist.size})", style = MaterialTheme.typography.titleSmall)
                checklist.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = item.isDone,
                            onCheckedChange = { viewModel.toggleCraftChecklistItem(item.id) }
                        )
                        Text(
                            "[${item.stage}] ${item.label}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                            color = if (item.isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                        )
                        IconButton(onClick = { viewModel.deleteCraftChecklistItem(item.id) }) {
                            Icon(Icons.Default.Close, contentDescription = "Remove task", modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newTask,
                        onValueChange = { newTask = it },
                        label = { Text("Add checklist task") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            if (newTask.isNotBlank()) {
                                viewModel.addCraftChecklistItem(selectedProject.id, selectedProject.stage, newTask)
                                newTask = ""
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = "Add Task")
                    }
                }
            }
        }

        // Evidence Locker + Add Note
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Evidence Locker (${evidence.size})", style = MaterialTheme.typography.titleSmall)
                    OutlinedButton(
                        onClick = {
                            viewModel.exportCraftBundle(selectedProject.id, markdown = false) { json ->
                                copyToClipboard(context, viewModel, "Craft Bundle JSON", json)
                                onStatus("Copied JSON bundle (${json.length} chars)")
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Copy JSON", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = noteTitle,
                        onValueChange = { noteTitle = it },
                        label = { Text("Note title") },
                        singleLine = true,
                        modifier = Modifier.weight(0.45f)
                    )
                    OutlinedTextField(
                        value = noteBody,
                        onValueChange = { noteBody = it },
                        label = { Text("Hypothesis / finding") },
                        singleLine = true,
                        modifier = Modifier.weight(0.55f)
                    )
                }
                Button(
                    onClick = {
                        if (noteTitle.isNotBlank() || noteBody.isNotBlank()) {
                            viewModel.addCraftNote(
                                selectedProject.id,
                                noteTitle.ifBlank { "Finding" },
                                noteBody
                            ) { onStatus(it) }
                            noteTitle = ""
                            noteBody = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Save Note to Evidence Locker")
                }

                evidence.take(15).forEach { ev ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "#${ev.id} [${ev.kind}] ${ev.title}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (ev.summary.isNotBlank()) {
                                    Text(ev.summary, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            IconButton(onClick = { copyToClipboard(context, viewModel, ev.title, ev.jsonPayload) }) {
                                Icon(CobaltIcons.ContentCopy, contentDescription = "Copy Evidence JSON", modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { viewModel.deleteCraftEvidence(ev.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete Evidence", modifier = Modifier.size(16.dp), tint = CobaltDanger)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CraftBlueprintView(
    selectedProject: CraftProjectEntity?,
    blueprintJson: JSONObject?,
    blueprintMd: String,
    isBusy: Boolean,
    context: Context,
    viewModel: BrowserViewModel,
    onCapture: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Website Study Blueprint", style = MaterialTheme.typography.titleSmall)
            Text(
                "Extracts design tokens (colors, fonts, radii, CSS vars), semantic layout geometry, headings, and component inventory.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = onCapture,
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("craft_capture_blueprint_btn")
            ) {
                Text(if (selectedProject != null) "Capture & Save to ${selectedProject.name}" else "Capture Blueprint")
            }
            if (blueprintMd.isNotBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { copyToClipboard(context, viewModel, "Blueprint MD", blueprintMd) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text("Copy Markdown") }
                    OutlinedButton(
                        onClick = { copyToClipboard(context, viewModel, "Blueprint JSON", blueprintJson?.toString(2).orEmpty()) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text("Copy JSON") }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        blueprintMd.take(4000),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CraftMultiWidthView(
    selectedProject: CraftProjectEntity?,
    multiWidthJson: JSONObject?,
    evidence: List<CraftEvidenceEntity>,
    isBusy: Boolean,
    onCapture: (List<Int>) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Responsive Multi-Width Capture", style = MaterialTheme.typography.titleSmall)
            Text(
                "Steps the active WebView through Mobile (390px), Tablet (768px), and Desktop (1280px), captures metrics + screenshots, then restores your layout.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = { onCapture(listOf(390, 768, 1280)) },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("craft_multi_width_btn")
            ) {
                Text(if (selectedProject != null) "Run 390 / 768 / 1280 & Save" else "Run 390 / 768 / 1280 Study")
            }

            multiWidthJson?.optJSONArray("captures")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val m = item.optJSONObject("metrics")
                    val overflow = m?.optBoolean("horizontalOverflow", false) == true
                    Text(
                        "${item.optInt("targetWidthPx")}px • ${m?.optInt("domNodes") ?: 0} nodes • overflow=${if (overflow) "YES" else "no"} • shot=${item.optBoolean("screenshotOk")}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = if (overflow) CobaltDanger else CobaltSuccess
                    )
                }
            }

            val savedShots = evidence.filter { it.kind == "MULTI_WIDTH" && !it.imagePath.isNullOrBlank() }.take(3)
            if (savedShots.isNotEmpty()) {
                Text("Saved Responsive Thumbnails", style = MaterialTheme.typography.labelSmall)
                savedShots.forEach { ev ->
                    val bmp = remember(ev.imagePath) {
                        ev.imagePath?.takeIf { File(it).exists() }?.let { BitmapFactory.decodeFile(it)?.asImageBitmap() }
                    }
                    bmp?.let {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${ev.widthPx}px • ${ev.title}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Image(
                                bitmap = it,
                                contentDescription = ev.title,
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 180.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                            )
                        }
                    }
                }
            }
        }
    }
}
