package com.example.grounding.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.example.grounding.app.service.SessionHistoryRecorder
import com.example.grounding.core.common.WallClock
import com.example.grounding.core.database.DatabaseMigrations
import com.example.grounding.core.database.EncryptedLocalHistoryRepository
import com.example.grounding.core.database.GroundingDatabase
import com.example.grounding.core.database.LocalDataDeletion
import com.example.grounding.core.database.LocalHistoryRepository
import com.example.grounding.core.database.crypto.AesGcmFieldCipher
import com.example.grounding.core.database.crypto.AndroidKeyStoreKeyProvider
import com.example.grounding.core.database.crypto.FieldCipher
import com.example.grounding.core.preferences.UserPreferencesDataSource
import com.example.grounding.core.preferences.UserPreferencesRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Composition root for local persistence: non-sensitive DataStore preferences and
 * Android Keystore-backed encrypted Room storage (architecture spec §14, ADR 0006).
 */
@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    private const val PREFERENCES_FILE_NAME = "grounding_user_preferences"
    private const val DATABASE_NAME = "grounding_local.db"

    @Provides
    @Singleton
    fun wallClock(): WallClock = WallClock { System.currentTimeMillis() }

    @Provides
    @Singleton
    fun preferencesDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            produceFile = { context.preferencesDataStoreFile(PREFERENCES_FILE_NAME) },
        )

    @Provides
    @Singleton
    fun userPreferencesRepository(dataStore: DataStore<Preferences>): UserPreferencesRepository =
        UserPreferencesDataSource(dataStore)

    @Provides
    @Singleton
    fun fieldCipher(): FieldCipher = AesGcmFieldCipher(AndroidKeyStoreKeyProvider())

    @Provides
    @Singleton
    fun groundingDatabase(
        @ApplicationContext context: Context,
    ): GroundingDatabase =
        Room.databaseBuilder(context, GroundingDatabase::class.java, DATABASE_NAME)
            .addMigrations(DatabaseMigrations.MIGRATION_1_2)
            .build()

    @Provides
    @Singleton
    fun localHistoryRepository(
        database: GroundingDatabase,
        cipher: FieldCipher,
    ): LocalHistoryRepository = EncryptedLocalHistoryRepository(database, cipher)

    @Provides
    fun localDataDeletion(recorder: SessionHistoryRecorder): LocalDataDeletion = recorder
}
