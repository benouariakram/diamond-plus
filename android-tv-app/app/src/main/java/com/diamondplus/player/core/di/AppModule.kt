package com.diamondplus.player.core.di

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.diamondplus.player.data.local.DiamondMediaDao
import com.diamondplus.player.data.local.DiamondRoomDatabase
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

data class OptionalFirestore(val instance: FirebaseFirestore?)

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    @Provides
    @Singleton
    fun provideRoomDatabase(@ApplicationContext context: Context): DiamondRoomDatabase =
        Room.databaseBuilder(
            context,
            DiamondRoomDatabase::class.java,
            "diamond_plus_catalog_v2.db"
        )
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addMigrations(DiamondRoomDatabase.MIGRATION_5_6)
            .addCallback(object : RoomDatabase.Callback() {
                override fun onOpen(db: SupportSQLiteDatabase) {
                    super.onOpen(db)
                    runCatching {
                        db.execSQL("PRAGMA synchronous = NORMAL")
                        db.execSQL("PRAGMA temp_store = MEMORY")
                        db.execSQL("PRAGMA cache_size = -16000")
                    }
                }
            })
            .fallbackToDestructiveMigration()
            .build()

    @Provides
    @Singleton
    fun provideMediaDao(db: DiamondRoomDatabase): DiamondMediaDao = db.mediaDao()

    @Provides
    @Singleton
    fun provideOptionalFirestore(@ApplicationContext context: Context): OptionalFirestore {
        val db = runCatching {
            if (FirebaseApp.getApps(context).isNotEmpty()) {
                FirebaseFirestore.getInstance()
            } else {
                null
            }
        }.getOrNull()
        return OptionalFirestore(db)
    }
}
