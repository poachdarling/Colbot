package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.CraftChecklistEntity
import com.example.data.model.CraftEvidenceEntity
import com.example.data.model.CraftProjectEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CraftProjectDao {
    @Query("SELECT * FROM craft_projects ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<CraftProjectEntity>>

    @Query("SELECT * FROM craft_projects ORDER BY updatedAt DESC")
    suspend fun getAll(): List<CraftProjectEntity>

    @Query("SELECT * FROM craft_projects WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CraftProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(project: CraftProjectEntity): Long

    @Update
    suspend fun update(project: CraftProjectEntity)

    @Query("DELETE FROM craft_projects WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("UPDATE craft_projects SET stage = :stage, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateStage(id: Long, stage: String, updatedAt: Long = System.currentTimeMillis()): Int

    @Query("UPDATE craft_projects SET brief = :brief, notes = :notes, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateBriefAndNotes(id: Long, brief: String, notes: String, updatedAt: Long = System.currentTimeMillis()): Int

    @Query("UPDATE craft_projects SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun touch(id: Long, updatedAt: Long = System.currentTimeMillis())
}

@Dao
interface CraftEvidenceDao {
    @Query("SELECT * FROM craft_evidence WHERE projectId = :projectId ORDER BY createdAt DESC")
    fun observeForProject(projectId: Long): Flow<List<CraftEvidenceEntity>>

    @Query("SELECT * FROM craft_evidence WHERE projectId = :projectId ORDER BY createdAt DESC")
    suspend fun getForProject(projectId: Long): List<CraftEvidenceEntity>

    @Query("SELECT * FROM craft_evidence WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CraftEvidenceEntity?

    @Query("SELECT imagePath FROM craft_evidence WHERE projectId = :projectId AND imagePath IS NOT NULL")
    suspend fun getImagePathsForProject(projectId: Long): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(evidence: CraftEvidenceEntity): Long

    @Query("DELETE FROM craft_evidence WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}

@Dao
interface CraftChecklistDao {
    @Query("SELECT * FROM craft_checklist WHERE projectId = :projectId ORDER BY createdAt ASC")
    fun observeForProject(projectId: Long): Flow<List<CraftChecklistEntity>>

    @Query("SELECT * FROM craft_checklist WHERE projectId = :projectId ORDER BY createdAt ASC")
    suspend fun getForProject(projectId: Long): List<CraftChecklistEntity>

    @Query("SELECT * FROM craft_checklist WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CraftChecklistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: CraftChecklistEntity): Long

    @Query("UPDATE craft_checklist SET isDone = :isDone WHERE id = :id")
    suspend fun setDone(id: Long, isDone: Boolean): Int

    @Query("DELETE FROM craft_checklist WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}
