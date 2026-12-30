package com.eternalvpn.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VpnConfigDao {

    @Query("SELECT * FROM vpn_configs ORDER BY pinned DESC, blacklisted ASC, name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<VpnConfigEntity>>

    @Query("SELECT * FROM vpn_configs WHERE fingerprint = :fingerprint LIMIT 1")
    suspend fun findByFingerprint(fingerprint: String): VpnConfigEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: VpnConfigEntity): Long

    @Update
    suspend fun update(entity: VpnConfigEntity): Int

    @Query("DELETE FROM vpn_configs WHERE fingerprint = :fingerprint")
    suspend fun deleteByFingerprint(fingerprint: String)

    @Query("UPDATE vpn_configs SET pinned = :pinned, updatedAtEpochMs = :updatedAt WHERE fingerprint = :fingerprint")
    suspend fun setPinned(fingerprint: String, pinned: Boolean, updatedAt: Long)

    @Query("UPDATE vpn_configs SET blacklisted = :blacklisted, updatedAtEpochMs = :updatedAt WHERE fingerprint = :fingerprint")
    suspend fun setBlacklisted(fingerprint: String, blacklisted: Boolean, updatedAt: Long)

    @Query("SELECT COUNT(*) FROM vpn_configs")
    suspend fun count(): Int
}
