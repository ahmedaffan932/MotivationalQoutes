package com.example.motivational.qoutes.database

import androidx.lifecycle.LiveData

class QuotRepository(private val myDao: QuotDao) {
    val readAllData: LiveData<List<QuotModel>> = myDao.readAllVideos()

    suspend fun updateQoute(qoute: QuotModel){
        myDao.updateQoute(qoute)
    }
    suspend fun readByCat(cat:String): List<QuotModel>{
        return myDao.readByCat(cat)
    }
    suspend fun readAllFav(): List<QuotModel>{
        return myDao.readAllFav()
    }
    fun getRandomObject(): QuotModel?{
        return myDao.getRandomObject()
    }

}
