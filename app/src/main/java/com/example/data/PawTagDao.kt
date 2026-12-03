package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PawTagDao {

    @Query("SELECT * FROM my_fursonas ORDER BY isActive DESC, updatedAt DESC")
    fun observeMyFursonas(): Flow<List<MyFursonaEntity>>

    @Query("SELECT * FROM my_fursonas ORDER BY isActive DESC, updatedAt DESC")
    suspend fun getAllMyFursonasOnce(): List<MyFursonaEntity>

    @Query("SELECT * FROM my_fursonas WHERE id = :id LIMIT 1")
    suspend fun getMyFursonaById(id: String): MyFursonaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMyFursona(entity: MyFursonaEntity)

    @Query("UPDATE my_fursonas SET isActive = 0")
    suspend fun clearAllActiveFlags()

    @Query("UPDATE my_fursonas SET isActive = 1, updatedAt = :timestamp WHERE id = :id")
    suspend fun markFursonaActive(id: String, timestamp: Long)

    @Delete
    suspend fun deleteMyFursona(entity: MyFursonaEntity)

    @Query("SELECT * FROM tagged_fursonas ORDER BY lastTaggedAt DESC")
    fun observeTaggedFursonas(): Flow<List<TaggedFursonaEntity>>

    @Query("SELECT * FROM tagged_fursonas ORDER BY lastTaggedAt DESC")
    suspend fun getAllTaggedFursonasOnce(): List<TaggedFursonaEntity>

    @Query("SELECT * FROM tagged_fursonas WHERE id = :id LIMIT 1")
    fun observeTaggedById(id: String): Flow<TaggedFursonaEntity?>

    @Query("SELECT * FROM tagged_fursonas WHERE id = :id LIMIT 1")
    suspend fun getTaggedById(id: String): TaggedFursonaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTaggedFursona(entity: TaggedFursonaEntity)

    @Query("UPDATE tagged_fursonas SET isFavorite = :favorite WHERE id = :id")
    suspend fun updateTaggedFavorite(id: String, favorite: Boolean)

    @Query("UPDATE tagged_fursonas SET meetNote = :note WHERE id = :id")
    suspend fun updateTaggedMeetNote(id: String, note: String)

    @Query("UPDATE tagged_fursonas SET localPhotoPath = :photoPath WHERE id = :id")
    suspend fun updateTaggedPhoto(id: String, photoPath: String)

    @Delete
    suspend fun deleteTaggedFursona(entity: TaggedFursonaEntity)
}
