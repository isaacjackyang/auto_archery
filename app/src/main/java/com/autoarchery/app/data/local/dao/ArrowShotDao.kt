package com.autoarchery.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.autoarchery.app.data.local.entity.ArrowShotEntity

@Dao
interface ArrowShotDao {
    @Query("""SELECT a.* FROM arrow_shot a JOIN training_end e ON a.end_id = e.id
        WHERE e.session_id IN (:sessionIds) AND a.is_deleted = 0
        AND a.result_status IN ('CONFIRMED', 'CORRECTED')
        ORDER BY a.detected_at""")
    suspend fun approvedForSessions(sessionIds: List<String>): List<ArrowShotEntity>

    @Query("SELECT * FROM arrow_shot WHERE id = :shotId LIMIT 1")
    suspend fun getById(shotId: String): ArrowShotEntity?

    @Query(
        """
        SELECT * FROM arrow_shot
        WHERE end_id = :endId AND is_deleted = 0
        ORDER BY arrow_index ASC
        """,
    )
    suspend fun getForEnd(endId: String): List<ArrowShotEntity>

    @Upsert
    suspend fun upsert(arrowShot: ArrowShotEntity)
}
