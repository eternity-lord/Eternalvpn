package com.eternalvpn.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [VpnConfigEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class EternalVpnDatabase : RoomDatabase() {
    abstract fun vpnConfigDao(): VpnConfigDao
}
