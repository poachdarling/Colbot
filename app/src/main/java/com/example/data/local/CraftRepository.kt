package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.data.model.CraftChecklistEntity
import com.example.data.model.CraftEvidenceEntity
import com.example.data.model.CraftProjectEntity
import com.example.data.model.CraftStages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class CraftRepository(
    context: Context,
    private val projectDao: CraftProjectDao,
    private val evidenceDao: CraftEvidenceDao,
    private val checklistDao: CraftChecklistDao
) {
    private val evidenceDir: File = File(context.applicationContext.filesDir, "craft_evidence").apply {
        mkdirs()
    }

    fun observeProjects(): Flow<List<CraftProjectEntity>> = projectDao.observeAll()

    fun observeEvidence(projectId: Long): Flow<List<CraftEvidenceEntity>> =
        evidenceDao.observeForProject(projectId)

    fun observeChecklist(projectId: Long): Flow<List<CraftChecklistEntity>> =
        checklistDao.observeForProject(projectId)

    suspend fun listProjects(): List<CraftProjectEntity> = projectDao.getAll()

    suspend fun getProject(id: Long): CraftProjectEntity? = projectDao.getById(id)

    suspend fun createProject(
        name: String,
        targetUrl: String,
        brief: String = "",
        stage: String = CraftStages.STUDY
    ): CraftProjectEntity {
        val now = System.currentTimeMillis()
        val safeName = name.trim().ifBlank { "Untitled Study" }.take(80)
        val normalizedStage = CraftStages.normalize(stage)
        val id = projectDao.insert(
            CraftProjectEntity(
                name = safeName,
                targetUrl = targetUrl.trim(),
                stage = normalizedStage,
                brief = brief.trim(),
                createdAt = now,
                updatedAt = now
            )
        )
        // Seed practical Study -> Build -> Check checklist defaults
        listOf(
            CraftStages.STUDY to "Capture Design Blueprint & tokens",
            CraftStages.STUDY to "Map JS bundles & API surface",
            CraftStages.STUDY to "Run multi-width capture (390 / 768 / 1280)",
            CraftStages.BUILD to "Implement core layout & typography",
            CraftStages.CHECK to "Run visual & structural diff against baseline"
        ).forEach { (st, label) ->
            checklistDao.insert(CraftChecklistEntity(projectId = id, stage = st, label = label))
        }
        return projectDao.getById(id)!!
    }

    suspend fun updateProjectStage(id: Long, stage: String): Boolean =
        projectDao.updateStage(id, CraftStages.normalize(stage)) > 0

    suspend fun updateProjectBriefAndNotes(id: Long, brief: String, notes: String): Boolean =
        projectDao.updateBriefAndNotes(id, brief, notes) > 0

    suspend fun deleteProject(id: Long): Boolean = withContext(Dispatchers.IO) {
        val paths = evidenceDao.getImagePathsForProject(id)
        val deleted = projectDao.deleteById(id) > 0
        if (deleted) {
            paths.forEach { path -> runCatching { File(path).delete() } }
        }
        deleted
    }

    suspend fun saveImageBytes(bytes: ByteArray, ext: String = "jpg"): String = withContext(Dispatchers.IO) {
        val file = File(evidenceDir, "ev_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.$ext")
        FileOutputStream(file).use { it.write(bytes) }
        file.absolutePath
    }

    suspend fun saveBitmap(bitmap: Bitmap, format: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG, quality: Int = 92): String =
        withContext(Dispatchers.IO) {
            val ext = if (format == Bitmap.CompressFormat.JPEG) "jpg" else "png"
            val file = File(evidenceDir, "ev_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.$ext")
            FileOutputStream(file).use { out -> bitmap.compress(format, quality, out) }
            file.absolutePath
        }

    suspend fun loadBitmap(imagePath: String?): Bitmap? = withContext(Dispatchers.IO) {
        if (imagePath.isNullOrBlank()) return@withContext null
        val file = File(imagePath)
        if (!file.exists()) return@withContext null
        BitmapFactory.decodeFile(file.absolutePath)
    }

    suspend fun addEvidence(
        projectId: Long,
        kind: String,
        title: String,
        summary: String,
        jsonPayload: String = "{}",
        imagePath: String? = null,
        widthPx: Int = 0,
        tags: String = ""
    ): CraftEvidenceEntity {
        val id = evidenceDao.insert(
            CraftEvidenceEntity(
                projectId = projectId,
                kind = kind,
                title = title.trim().ifBlank { kind }.take(120),
                summary = summary.trim().take(500),
                jsonPayload = jsonPayload,
                imagePath = imagePath,
                widthPx = widthPx,
                tags = tags.trim()
            )
        )
        projectDao.touch(projectId)
        return evidenceDao.getById(id)!!
    }

    suspend fun listEvidence(projectId: Long): List<CraftEvidenceEntity> =
        evidenceDao.getForProject(projectId)

    suspend fun getEvidence(id: Long): CraftEvidenceEntity? = evidenceDao.getById(id)

    suspend fun deleteEvidence(id: Long): Boolean = withContext(Dispatchers.IO) {
        val ev = evidenceDao.getById(id) ?: return@withContext false
        val deleted = evidenceDao.deleteById(id) > 0
        if (deleted) {
            ev.imagePath?.let { path -> runCatching { File(path).delete() } }
        }
        deleted
    }

    suspend fun listChecklist(projectId: Long): List<CraftChecklistEntity> =
        checklistDao.getForProject(projectId)

    suspend fun addChecklistItem(projectId: Long, stage: String, label: String): CraftChecklistEntity {
        val id = checklistDao.insert(
            CraftChecklistEntity(
                projectId = projectId,
                stage = CraftStages.normalize(stage),
                label = label.trim().ifBlank { "Untitled task" }.take(160)
            )
        )
        projectDao.touch(projectId)
        return checklistDao.getById(id)!!
    }

    suspend fun toggleChecklistItem(id: Long, isDone: Boolean? = null): CraftChecklistEntity? {
        val existing = checklistDao.getById(id) ?: return null
        val target = isDone ?: !existing.isDone
        checklistDao.setDone(id, target)
        projectDao.touch(existing.projectId)
        return checklistDao.getById(id)
    }

    suspend fun deleteChecklistItem(id: Long): Boolean = checklistDao.deleteById(id) > 0

    suspend fun exportBundleJson(projectId: Long): JSONObject? {
        val project = projectDao.getById(projectId) ?: return null
        val evidence = evidenceDao.getForProject(projectId)
        val checklist = checklistDao.getForProject(projectId)
        return JSONObject().apply {
            put("format", "cobalt-craft-bundle/v1")
            put("exportedAt", System.currentTimeMillis())
            put("project", project.toJson())
            put("checklist", JSONArray().apply { checklist.forEach { put(it.toJson()) } })
            put("evidence", JSONArray().apply { evidence.forEach { put(it.toJson(includePayload = true)) } })
        }
    }

    suspend fun exportBundleMarkdown(projectId: Long): String? {
        val project = projectDao.getById(projectId) ?: return null
        val evidence = evidenceDao.getForProject(projectId)
        val checklist = checklistDao.getForProject(projectId)
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        return buildString {
            appendLine("# Craft Study: ${project.name}")
            appendLine()
            appendLine("- **Stage**: `${project.stage}`")
            if (project.targetUrl.isNotBlank()) appendLine("- **Target URL**: ${project.targetUrl}")
            appendLine("- **Updated**: ${sdf.format(Date(project.updatedAt))}")
            appendLine()
            if (project.brief.isNotBlank()) {
                appendLine("## Brief")
                appendLine(project.brief)
                appendLine()
            }
            if (project.notes.isNotBlank()) {
                appendLine("## Notes & Hypotheses")
                appendLine(project.notes)
                appendLine()
            }
            appendLine("## Checklist (${checklist.count { it.isDone }}/${checklist.size})")
            checklist.forEach { item ->
                val mark = if (item.isDone) "x" else " "
                appendLine("- [$mark] **[${item.stage}]** ${item.label}")
            }
            appendLine()
            appendLine("## Evidence Locker (${evidence.size} items)")
            evidence.forEach { ev ->
                appendLine("### ${ev.title} (`${ev.kind}`)")
                if (ev.summary.isNotBlank()) appendLine(ev.summary)
                if (ev.widthPx > 0) appendLine("- Viewport: `${ev.widthPx}px`")
                if (ev.imagePath != null) appendLine("- Local image: `${File(ev.imagePath).name}`")
                appendLine("- Captured: ${sdf.format(Date(ev.createdAt))}")
                appendLine()
            }
        }
    }
}

fun CraftProjectEntity.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("name", name)
    put("targetUrl", targetUrl)
    put("stage", stage)
    put("brief", brief)
    put("notes", notes)
    put("createdAt", createdAt)
    put("updatedAt", updatedAt)
}

fun CraftEvidenceEntity.toJson(includePayload: Boolean = false): JSONObject = JSONObject().apply {
    put("id", id)
    put("projectId", projectId)
    put("kind", kind)
    put("title", title)
    put("summary", summary)
    put("widthPx", widthPx)
    put("tags", tags)
    put("hasImage", !imagePath.isNullOrBlank())
    put("createdAt", createdAt)
    if (includePayload) {
        val parsed = runCatching { JSONObject(jsonPayload) }.getOrNull()
        put("payload", parsed ?: jsonPayload)
    }
}

fun CraftChecklistEntity.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("projectId", projectId)
    put("stage", stage)
    put("label", label)
    put("isDone", isDone)
    evidenceId?.let { put("evidenceId", it) }
    put("createdAt", createdAt)
}
