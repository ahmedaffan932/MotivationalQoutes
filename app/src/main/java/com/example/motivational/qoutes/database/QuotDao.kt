package com.example.motivational.qoutes.database

import androidx.lifecycle.LiveData
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update

@Dao
interface QuotDao {
    @Insert
    suspend fun insertMainBatch(rows: List<QuotModel>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(rows: List<QuotModel>)

    @Query("SELECT COUNT(*) FROM quots WHERE Category != :seasonCategory")
    suspend fun countMain(seasonCategory: String): Int

    @Query("SELECT id FROM quots WHERE id < 0")
    suspend fun seasonIds(): List<Int>

    @Query("UPDATE quots SET Quote = :quote, Author = :author, Tags = :tagsJson, Popularity = :popularity WHERE id = :id")
    suspend fun updateSeedText(id: Int, quote: String, author: String, tagsJson: String, popularity: Double)

    @Query("DELETE FROM quots WHERE id = :id AND id < 0 AND isFav != 1")
    suspend fun deleteDroppedSeed(id: Int)

    @Query("SELECT * FROM quots ORDER BY id ASC")
    fun readAllVideos(): LiveData<List<QuotModel>>

    @Query("SELECT * FROM quots WHERE Category =:cat ORDER BY Popularity DESC")
    suspend fun readByCat(cat:String): List<QuotModel>

    @Query("SELECT * FROM quots WHERE isFav = 1")
    suspend fun readAllFav(): List<QuotModel>

    @Update
    suspend fun updateQoute(qoute: QuotModel)

    @Query("SELECT * FROM quots WHERE id > 0 ORDER BY RANDOM() LIMIT 1")
    fun getRandomObject(): QuotModel?

}
