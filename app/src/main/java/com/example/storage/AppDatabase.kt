package com.example.storage

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.models.BuildRecord
import com.example.models.ProjectMetadata
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val slug: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int,
    val targetSdk: Int,
    val compileSdk: Int,
    val buildToolsVersion: String,
    val originalApkPath: String,
    val originalApkSize: Long,
    val splitApkCount: Int,
    val projectDirPath: String,
    val createdAt: Long,
    val updatedAt: Long,
    val availableAbisCsv: String,
    val dexFileCount: Int,
    val classCount: Int,
    val resourceCount: Int,
    val assetCount: Int,
    val originalSignerSha256: String,
    val originalSignerSubject: String,
    val modificationsCount: Int,
    val status: String
) {
    fun toModel(): ProjectMetadata = ProjectMetadata(
        id = id,
        name = name,
        slug = slug,
        packageName = packageName,
        versionName = versionName,
        versionCode = versionCode,
        minSdk = minSdk,
        targetSdk = targetSdk,
        compileSdk = compileSdk,
        buildToolsVersion = buildToolsVersion,
        originalApkPath = originalApkPath,
        originalApkSize = originalApkSize,
        splitApkCount = splitApkCount,
        projectDirPath = projectDirPath,
        createdAt = createdAt,
        updatedAt = updatedAt,
        availableAbis = availableAbisCsv.split(",").filter { it.isNotBlank() },
        dexFileCount = dexFileCount,
        classCount = classCount,
        resourceCount = resourceCount,
        assetCount = assetCount,
        originalSignerSha256 = originalSignerSha256,
        originalSignerSubject = originalSignerSubject,
        modificationsCount = modificationsCount,
        status = status
    )

    companion object {
        fun fromModel(m: ProjectMetadata): ProjectEntity = ProjectEntity(
            id = m.id,
            name = m.name,
            slug = m.slug,
            packageName = m.packageName,
            versionName = m.versionName,
            versionCode = m.versionCode,
            minSdk = m.minSdk,
            targetSdk = m.targetSdk,
            compileSdk = m.compileSdk,
            buildToolsVersion = m.buildToolsVersion,
            originalApkPath = m.originalApkPath,
            originalApkSize = m.originalApkSize,
            splitApkCount = m.splitApkCount,
            projectDirPath = m.projectDirPath,
            createdAt = m.createdAt,
            updatedAt = m.updatedAt,
            availableAbisCsv = m.availableAbis.joinToString(","),
            dexFileCount = m.dexFileCount,
            classCount = m.classCount,
            resourceCount = m.resourceCount,
            assetCount = m.assetCount,
            originalSignerSha256 = m.originalSignerSha256,
            originalSignerSubject = m.originalSignerSubject,
            modificationsCount = m.modificationsCount,
            status = m.status
        )
    }
}

@Entity(tableName = "build_history")
data class BuildHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: String,
    val projectName: String,
    val packageName: String,
    val variant: String,
    val abiTarget: String,
    val signingMode: String,
    val outputApkPath: String,
    val outputSizeBytes: Long,
    val durationMs: Long,
    val verified: Boolean,
    val verifySchemes: String,
    val signerFingerprint: String,
    val status: String,
    val errorSummary: String,
    val timestampMs: Long
) {
    fun toModel(): BuildRecord = BuildRecord(
        id = id,
        projectId = projectId,
        projectName = projectName,
        packageName = packageName,
        variant = variant,
        abiTarget = abiTarget,
        signingMode = signingMode,
        outputApkPath = outputApkPath,
        outputSizeBytes = outputSizeBytes,
        durationMs = durationMs,
        verified = verified,
        verifySchemes = verifySchemes,
        signerFingerprint = signerFingerprint,
        status = status,
        errorSummary = errorSummary,
        timestampMs = timestampMs
    )
}

@Entity(tableName = "favorite_activities")
data class FavoriteActivityEntity(
    @PrimaryKey val componentFull: String,
    val appName: String,
    val packageName: String,
    val className: String,
    val label: String,
    val addedAtMs: Long
)

@Entity(tableName = "recent_scanned_packages")
data class RecentScanEntity(
    @PrimaryKey val packageName: String,
    val appName: String,
    val activityCount: Int,
    val exportedCount: Int,
    val scannedAtMs: Long
)

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface BuildHistoryDao {
    @Query("SELECT * FROM build_history ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<BuildHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: BuildHistoryEntity): Long

    @Query("DELETE FROM build_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM build_history")
    suspend fun clearAll()
}

@Dao
interface ActivityMetaDao {
    @Query("SELECT * FROM favorite_activities ORDER BY addedAtMs DESC")
    fun observeFavorites(): Flow<List<FavoriteActivityEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(entity: FavoriteActivityEntity)

    @Query("DELETE FROM favorite_activities WHERE componentFull = :componentFull")
    suspend fun removeFavorite(componentFull: String)

    @Query("SELECT * FROM recent_scanned_packages ORDER BY scannedAtMs DESC LIMIT 30")
    fun observeRecentScans(): Flow<List<RecentScanEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun recordScan(entity: RecentScanEntity)
}

@Database(
    entities = [
        ProjectEntity::class,
        BuildHistoryEntity::class,
        FavoriteActivityEntity::class,
        RecentScanEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun buildHistoryDao(): BuildHistoryDao
    abstract fun activityMetaDao(): ActivityMetaDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "apk_studio_pro.db"
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
