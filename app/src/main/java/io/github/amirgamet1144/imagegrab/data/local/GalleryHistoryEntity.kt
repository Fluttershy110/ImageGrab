package io.github.amirgamet1144.imagegrab.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "gallery_history",
    indices = [Index(value = ["url"], unique = true)]
)
data class GalleryHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val domain: String,
    val thumbnailUrl: String?,
    val imageCount: Int,
    val projectName: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isBookmarked: Boolean = false
)
