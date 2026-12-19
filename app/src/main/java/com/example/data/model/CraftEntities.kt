package com.example.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object CraftStages {
    const val STUDY = "STUDY"
    const val BUILD = "BUILD"
    const val CHECK = "CHECK"
    const val READY = "READY"

    val ALL = listOf(STUDY, BUILD, CHECK, READY)

    fun normalize(value: String?): String {
        val upper = value?.trim()?.uppercase().orEmpty()
        return if (upper in ALL) upper else STUDY
    }
}

object CraftEvidenceKinds {
    const val BLUEPRINT = "BLUEPRINT"
    const val SCREENSHOT = "SCREENSHOT"
    const val MULTI_WIDTH = "MULTI_WIDTH"
    const val JS_API_MAP = "JS_API_MAP"
    const val DOM_SNAPSHOT = "DOM_SNAPSHOT"
    const val FILE_REPORT = "FILE_REPORT"
    const val DIFF_REPORT = "DIFF_REPORT"
    const val NOTE = "NOTE"
}

@Entity(tableName = "craft_projects")
data class CraftProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val targetUrl: String = "",
    val stage: String = CraftStages.STUDY,
    val brief: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "craft_evidence",
    foreignKeys = [
        ForeignKey(
            entity = CraftProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class CraftEvidenceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val kind: String,
    val title: String,
    val summary: String = "",
    val jsonPayload: String = "{}",
    val imagePath: String? = null,
    val widthPx: Int = 0,
    val tags: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "craft_checklist",
    foreignKeys = [
        ForeignKey(
            entity = CraftProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class CraftChecklistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val stage: String = CraftStages.STUDY,
    val label: String,
    val isDone: Boolean = false,
    val evidenceId: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)
