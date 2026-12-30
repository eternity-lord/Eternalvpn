package com.eternalvpn.data

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): EternalVpnDatabase =
        Room.databaseBuilder(context, EternalVpnDatabase::class.java, "eternalvpn.db")
            .addMigrations(MIGRATION_1_2)
            .build()

    @Provides
    fun provideVpnConfigDao(database: EternalVpnDatabase): VpnConfigDao = database.vpnConfigDao()

    @Provides
    @Singleton
    fun provideCredentialCipher(): CredentialCipher = KeystoreCredentialCipher()

    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("ALTER TABLE vpn_configs ADD COLUMN flow TEXT")
        }
    }
}
