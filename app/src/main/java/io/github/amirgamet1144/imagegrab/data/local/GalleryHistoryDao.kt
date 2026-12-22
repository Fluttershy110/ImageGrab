package io.github.amirgamet1144.imagegrab.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface GalleryHistoryDao {
    @Query("SELECT * FROM gallery_history ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<GalleryHistoryEntity>>

    @Query("SELECT * FROM gallery_history WHERE isBookmarked = 1 ORDER BY timestamp DESC")
    fun observeBookmarks(): Flow<List<GalleryHistoryEntity>>

    @Query("SELECT * FROM gallery_history WHERE url = :url LIMIT 1")
    suspend fun getByUrl(url: String): GalleryHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: GalleryHistoryEntity)

    @Query("UPDATE gallery_history SET isBookmarked = :bookmarked WHERE id = :id")
    suspend fun setBookmarked(id: Long, bookmarked: Boolean)

    @Query("UPDATE gallery_history SET isBookmarked = :bookmarked WHERE url = :url")
    suspend fun setBookmarkedByUrl(url: String, bookmarked: Boolean)

    @Query("DELETE FROM gallery_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM gallery_history WHERE isBookmarked = 0")
    suspend fun clearNonBookmarked()
}
