package io.github.amirgamet1144.imagegrab.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [GalleryHistoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun galleryHistoryDao(): GalleryHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "imagegrab.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class HistoryRepository(private val dao: GalleryHistoryDao) {
    val allHistory = dao.observeAll()
    val bookmarks = dao.observeBookmarks()

    suspend fun recordScan(
        url: String,
        title: String,
        domain: String,
        thumbnailUrl: String?,
        imageCount: Int,
        projectName: String
    ) {
        val existing = dao.getByUrl(url)
        val keepExistingStats = existing != null && existing.imageCount > imageCount && imageCount <= 1
        dao.upsert(
            GalleryHistoryEntity(
                id = existing?.id ?: 0,
                url = url,
                title = if (keepExistingStats) existing.title.ifBlank { domain } else title.ifBlank { domain },
                domain = domain,
                thumbnailUrl = if (keepExistingStats) existing.thumbnailUrl ?: thumbnailUrl else (thumbnailUrl ?: existing?.thumbnailUrl),
                imageCount = if (keepExistingStats) existing.imageCount else imageCount,
                projectName = projectName.ifBlank { existing?.projectName ?: domain },
                timestamp = System.currentTimeMillis(),
                isBookmarked = existing?.isBookmarked ?: false
            )
        )
    }

    suspend fun toggleBookmark(url: String, currentlyBookmarked: Boolean) {
        dao.setBookmarkedByUrl(url, !currentlyBookmarked)
    }

    suspend fun toggleBookmarkById(id: Long, currentlyBookmarked: Boolean) {
        dao.setBookmarked(id, !currentlyBookmarked)
    }

    suspend fun isBookmarked(url: String): Boolean {
        return dao.getByUrl(url)?.isBookmarked == true
    }

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    suspend fun clearHistory() = dao.clearNonBookmarked()
}
