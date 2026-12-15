package com.autoarchery.app

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object Migrations {
    val from1 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE training_session ADD COLUMN camera_lens_id TEXT")
            for (name in listOf("center_x_px","center_y_px","radius_x_px","radius_y_px","rotation_deg","confidence")) {
                db.execSQL("ALTER TABLE training_session ADD COLUMN calibration_$name REAL")
            }
            db.execSQL("ALTER TABLE training_session ADD COLUMN calibration_updated_at INTEGER")
        }
    }

    // Correct cached aggregates without discarding the original inputs or review history.
    val from2 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            val rows = " FROM arrow_shot WHERE end_id=training_end.id AND is_deleted=0"
            val ok = "$rows AND result_status IN ('CONFIRMED','CORRECTED')"
            db.execSQL("""UPDATE training_end SET
                detected_arrow_count=(SELECT COUNT(*)$ok),
                subtotal_score=(SELECT COALESCE(SUM(COALESCE(corrected_score_value,score_value)),0)$ok),
                ten_count=(SELECT COUNT(*)$ok AND COALESCE(corrected_score_value,score_value)=10),
                x_count=(SELECT COUNT(*)$ok AND COALESCE(corrected_is_x,is_x)=1),
                review_required=EXISTS(SELECT 1$rows AND result_status='REVIEW_REQUIRED')""")
            db.execSQL("""UPDATE training_end SET group_ctc_mm=NULL, accuracy_offset_mm=NULL,
                precision_mean_radius_mm=NULL, cpk_x=NULL, cpk_y=NULL WHERE review_required=1""")
            db.execSQL("""UPDATE training_session SET
                total_score=(SELECT COALESCE(SUM(subtotal_score),0) FROM training_end WHERE session_id=training_session.id),
                total_arrows=(SELECT COALESCE(SUM(detected_arrow_count),0) FROM training_end WHERE session_id=training_session.id)""")
            db.execSQL("UPDATE training_session SET avg_score=COALESCE(total_score*1.0/NULLIF(total_arrows,0),0)")
        }
    }
}
