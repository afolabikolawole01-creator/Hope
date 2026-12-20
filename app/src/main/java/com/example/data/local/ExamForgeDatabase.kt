package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        StudentEntity::class,
        FolderEntity::class,
        MaterialEntity::class,
        QuizEntity::class,
        QuestionEntity::class,
        AttemptEntity::class,
        AnswerEntity::class,
        SyncQueueEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ExamForgeDatabase : RoomDatabase() {
    abstract fun studentDao(): StudentDao
    abstract fun folderDao(): FolderDao
    abstract fun materialDao(): MaterialDao
    abstract fun quizDao(): QuizDao
    abstract fun attemptDao(): AttemptDao
    abstract fun syncQueueDao(): SyncQueueDao

    companion object {
        @Volatile
        private var instance: ExamForgeDatabase? = null

        fun getInstance(context: Context): ExamForgeDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ExamForgeDatabase::class.java,
                    "examforge.db"
                ).build().also { instance = it }
            }
        }
    }
}
