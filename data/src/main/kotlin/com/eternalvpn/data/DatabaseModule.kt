package com.eternalvpn.data

import android.content.Context
import androidx.room.Room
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
        Room.databaseBuilder(context, EternalVpnDatabase::class.java, "eternalvpn.db").build()

    @Provides
    fun provideVpnConfigDao(database: EternalVpnDatabase): VpnConfigDao = database.vpnConfigDao()

    @Provides
    @Singleton
    fun provideCredentialCipher(): CredentialCipher = KeystoreCredentialCipher()
}
