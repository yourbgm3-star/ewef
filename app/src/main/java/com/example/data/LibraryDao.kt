package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {

    @Query(
        """
        SELECT c.id, c.name, c.folderName, c.accentColorIndex, c.createdAtMillis,
               COUNT(i.id) AS itemCount,
               COALESCE(SUM(CASE WHEN i.itemType = 'PHOTO' THEN 1 ELSE 0 END), 0) AS photoCount,
               COALESCE(SUM(CASE WHEN i.itemType = 'VIDEO' THEN 1 ELSE 0 END), 0) AS videoCount,
               COALESCE(SUM(CASE WHEN i.itemType = 'FILE' THEN 1 ELSE 0 END), 0) AS fileCount
        FROM library_categories c
        LEFT JOIN library_items i ON i.categoryId = c.id
        GROUP BY c.id
        ORDER BY c.createdAtMillis DESC
        """
    )
    fun observeCategorySummaries(): Flow<List<LibraryCategorySummary>>

    @Query("SELECT * FROM library_categories ORDER BY createdAtMillis DESC")
    fun observeCategories(): Flow<List<LibraryCategoryEntity>>

    @Query("SELECT * FROM library_categories WHERE id = :categoryId LIMIT 1")
    suspend fun getCategoryById(categoryId: Long): LibraryCategoryEntity?

    @Query("SELECT * FROM library_items WHERE categoryId = :categoryId ORDER BY addedAtMillis DESC, id DESC")
    fun observeItemsByCategory(categoryId: Long): Flow<List<LibraryItemEntity>>

    @Query("SELECT * FROM library_items WHERE categoryId = :categoryId")
    suspend fun getItemsByCategorySync(categoryId: Long): List<LibraryItemEntity>

    @Query("SELECT * FROM library_items ORDER BY addedAtMillis DESC")
    fun observeAllItems(): Flow<List<LibraryItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategory(category: LibraryCategoryEntity): Long

    @Update
    suspend fun updateCategory(category: LibraryCategoryEntity)

    @Delete
    suspend fun deleteCategory(category: LibraryCategoryEntity)

    @Query("DELETE FROM library_categories WHERE id = :categoryId")
    suspend fun deleteCategoryById(categoryId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: LibraryItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<LibraryItemEntity>)

    @Delete
    suspend fun deleteItem(item: LibraryItemEntity)

    @Query("DELETE FROM library_items WHERE id = :itemId")
    suspend fun deleteItemById(itemId: Long)
}
