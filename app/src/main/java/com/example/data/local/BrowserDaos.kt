package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.BookmarkEntity
import com.example.data.model.BrowserProfile
import com.example.data.model.DownloadEntity
import com.example.data.model.ExtensionEntity
import com.example.data.model.ExtensionStorageEntity
import com.example.data.model.HistoryEntity
import com.example.data.model.ProxyConfigEntity
import com.example.data.model.SessionSnapshotEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<BrowserProfile>>

    @Query("SELECT * FROM profiles ORDER BY createdAt ASC")
    suspend fun getAll(): List<BrowserProfile>

    @Query("SELECT * FROM profiles WHERE id = :id")
    suspend fun getById(id: Long): BrowserProfile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(profile: BrowserProfile): Long

    @Update
    suspend fun update(profile: BrowserProfile)

    @Query("DELETE FROM profiles WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM profiles")
    suspend fun count(): Int
}

@Dao
interface ProxyDao {
    @Query("SELECT * FROM proxies ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ProxyConfigEntity>>

    @Query("SELECT * FROM proxies ORDER BY createdAt DESC")
    suspend fun getAll(): List<ProxyConfigEntity>

    @Query("SELECT * FROM proxies WHERE id = :id")
    suspend fun getById(id: Long): ProxyConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(proxy: ProxyConfigEntity): Long

    @Update
    suspend fun update(proxy: ProxyConfigEntity)

    @Query("DELETE FROM proxies WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM proxies")
    suspend fun count(): Int
}

@Dao
interface ExtensionDao {
    @Query("SELECT * FROM extensions ORDER BY isBuiltIn DESC, updatedAt DESC")
    fun observeAll(): Flow<List<ExtensionEntity>>

    @Query("SELECT * FROM extensions ORDER BY isBuiltIn DESC, updatedAt DESC")
    suspend fun getAll(): List<ExtensionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(ext: ExtensionEntity): Long

    @Update
    suspend fun update(ext: ExtensionEntity)

    @Query("DELETE FROM extensions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM extensions")
    suspend fun count(): Int
}

@Dao
interface ExtensionStorageDao {
    @Query("SELECT * FROM extension_storage WHERE extensionId = :extensionId")
    suspend fun getAllForExtension(extensionId: Long): List<ExtensionStorageEntity>

    @Query("SELECT storageValue FROM extension_storage WHERE compositeKey = :compositeKey")
    suspend fun getValue(compositeKey: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setValue(entry: ExtensionStorageEntity)

    @Query("DELETE FROM extension_storage WHERE compositeKey = :compositeKey")
    suspend fun deleteValue(compositeKey: String)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks WHERE profileId = :profileId ORDER BY createdAt DESC")
    fun observeForProfile(profileId: Long): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<BookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: BookmarkEntity): Long

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM bookmarks WHERE url = :url AND profileId = :profileId")
    suspend fun deleteByUrl(url: String, profileId: Long)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history WHERE profileId = :profileId ORDER BY visitedAt DESC LIMIT 500")
    fun observeForProfile(profileId: Long): Flow<List<HistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: HistoryEntity): Long

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM history WHERE profileId = :profileId")
    suspend fun clearForProfile(profileId: Long)
}

@Dao
interface SessionSnapshotDao {
    @Query("SELECT * FROM session_snapshots ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SessionSnapshotEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(snapshot: SessionSnapshotEntity): Long

    @Query("DELETE FROM session_snapshots WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(download: DownloadEntity): Long

    @Update
    suspend fun update(download: DownloadEntity)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM downloads WHERE status != 'DOWNLOADING'")
    suspend fun clearFinished()
}
