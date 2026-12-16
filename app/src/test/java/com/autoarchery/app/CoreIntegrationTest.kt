package com.autoarchery.app

import android.app.Application
import android.graphics.Rect
import androidx.camera.core.ImageInfo
import androidx.camera.core.ImageProxy
import androidx.room.Room
import com.autoarchery.app.data.local.AutoArcheryDatabase
import com.autoarchery.app.data.repository.*
import com.autoarchery.app.vision.TargetVisionAnalyzer
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import kotlin.math.hypot
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CoreIntegrationTest {
    private val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AutoArcheryDatabase::class.java)
        .allowMainThreadQueries().build()
    private val repo = SessionRepository(db, db.trainingSessionDao(), db.trainingEndDao(), db.arrowShotDao(),
        db.coachNoteDao(), db.operationLogDao(), db.sessionExportDao())
    private val setup = SessionSetupInput("a","Athlete",18,6,"FACE_122CM","")
    @After fun close() = db.close()

    private inline fun <reified T> proxy(crossinline value: (String)->Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, m, _ -> value(m.name) } as T

    private fun frame(shift: Int?, shade: Int): ImageProxy {
        val buffer = ByteBuffer.wrap(ByteArray(240*180) { i ->
            val x = i%240-120
            val y = i/240-90
            val r = hypot(x.toDouble(),y.toDouble())
            when {
                shift != null && x in 1..36 && y-shift in -3..3 -> shade
                r >= 80 -> 230
                (r/8).toInt()%2 == 0 -> 110
                else -> 180
            }.toByte()
        })
        val plane = proxy<ImageProxy.PlaneProxy> { when(it) {
            "getBuffer" -> buffer
            "getRowStride" -> 240
            else -> 1
        } }
        val info = proxy<ImageInfo> { 0 }
        return proxy { when(it) {
            "getCropRect" -> Rect(0,0,240,180)
            "getImageInfo" -> info
            "getPlanes" -> arrayOf(plane)
            else -> null
        } }
    }

    private fun replay(seq: List<Pair<Int?,Int>>): Int {
        val a = TargetVisionAnalyzer()
        var time = 0L
        a.clockMs = {time}
        a.sessionId = "test"
        var count = 0
        a.onShotDetected = { it.acknowledge(true); a.knownShotCount = ++count }
        for ((shift, shade) in listOf(null to 30) + seq) {
            val f = frame(shift,shade)
            repeat(16) { time += 33; a.analyze(f) }
        }
        return count
    }

    @Test fun continuousReplay() {
        assertEquals(0,replay(List(4){null to 30}))
        assertEquals(1,replay(List(8){0 to 30}))
        for (s in 1..4) assertEquals("shift $s",1,replay(listOf(0,s,0,s,0).map{it to 30}))
        assertEquals(1,replay(listOf(90,65,40,15).map{0 to it}))
    }

    @Test fun transactionsAndReview() = runBlocking {
        val id = repo.createSession(setup)
        val end = repo.getBundle(id)!!.currentEnd.id
        suspend fun append(event: String) = repo.recordDetectedShot(id,0f,0f,.5f,end,event)
        assertFalse(repo.confirmCurrentEnd(id,end,true))
        val same = List(4) { async(Dispatchers.Default) { append("same") } }.awaitAll()
        assertEquals(1,same.count { it!=null })
        assertEquals(0,repo.getSession(id)!!.totalScore)
        assertTrue(db.arrowShotDao().approvedForSessions(listOf(id)).isEmpty())
        assertFalse(repo.confirmCurrentEnd(id,end,true))
        repo.updateShotStatus("same","CONFIRMED")
        assertEquals(10,repo.getSession(id)!!.totalScore)
        assertEquals("same", db.arrowShotDao().approvedForSessions(listOf(id)).single().id)
        assertTrue(db.arrowShotDao().approvedForSessions(listOf("other")).isEmpty())
        repo.deleteLastShot(id,"same")
        assertTrue(db.arrowShotDao().approvedForSessions(listOf(id)).isEmpty())
        assertEquals(0,repo.getSession(id)!!.totalScore)
        assertTrue(repo.restoreDeletedShot(id,"same"))
        assertFalse(repo.confirmCurrentEnd(id,end))
        assertTrue(repo.confirmCurrentEnd(id,end,true))
        assertNull(append("late"))
        assertFalse(repo.confirmCurrentEnd(id,end,true))
    }

    @Test fun profilesPersistIndependently() = runBlocking {
        val athletes = AthleteRepository(db.athleteDao())
        val first = athletes.addAthlete("Jamie", "first")
        val second = athletes.addAthlete("Jamie", "second")
        athletes.updateProfile(first.id, "Taylor", "changed")
        assertEquals("Taylor", athletes.getById(first.id)?.displayName)
        assertEquals("changed", athletes.getById(first.id)?.notes)
        assertEquals("second", athletes.getById(second.id)?.notes)
    }

    @Test fun failedLogRollsBackInsert() = runBlocking {
        val id = repo.createSession(setup)
        val end = repo.getBundle(id)!!.currentEnd.id
        db.openHelper.writableDatabase.execSQL("CREATE TRIGGER fault BEFORE INSERT ON operation_log BEGIN SELECT RAISE(ABORT,'failure'); END")
        assertTrue(runCatching {repo.recordDetectedShot(id,0f,0f,.5f,end,"failed")}.isFailure)
        assertNull(db.arrowShotDao().getById("failed"))
        assertEquals(0,repo.getSession(id)!!.totalArrows)
    }

    @Test fun migrateExistingDatabases() {
        val context = RuntimeEnvironment.getApplication()
        for (v in 1..2) {
            val name = "upgrade-$v.db"
            val schema = java.io.File("schemas/com.autoarchery.app.data.local.AutoArcheryDatabase/$v.json")
            val entities = org.json.JSONObject(schema.readText()).getJSONObject("database").getJSONArray("entities")
            context.openOrCreateDatabase(name,0,null).use { sql ->
                for (i in 0 until entities.length()) {
                    val row = entities.getJSONObject(i)
                    sql.execSQL(row.getString("createSql").replace("\${TABLE_NAME}",row.getString("tableName")))
                }
                sql.execSQL("""INSERT INTO training_session(id,athlete_id,title,started_at,bow_type,distance_m,
                    target_face_code,arrows_per_end,arrow_diameter_mm,device_model,camera_mode,total_ends,
                    total_arrows,total_score,avg_score,created_at,updated_at)
                    VALUES('old','a','Keep',1,'T',18,'FACE_122CM',3,5.5,'D','M',0,0,0,0,1,1)""")
                sql.version = v
            }
            val migrated = Room.databaseBuilder(context, AutoArcheryDatabase::class.java,name)
                .addMigrations(Migrations.from1,Migrations.from2).allowMainThreadQueries().build()
            try {
                runBlocking { assertEquals("Keep",migrated.trainingSessionDao().getById("old")?.title) }
            } finally { migrated.close() }
        }
    }

    @Test fun historyFinishNotesAndCsv() = runBlocking {
        val id = repo.createSession(setup.copy(athleteName = "=A,Test",location="Indoor"))
        val end = repo.getBundle(id)!!.currentEnd.id
        assertFalse(repo.finish(id,end))
        repo.recordDetectedShot(id,0f,0f,.5f,end,"first")
        repo.recordDetectedShot(id,.2f,.3f,.5f,end,"second")
        repo.updateShotStatus("first","CONFIRMED")
        assertFalse(repo.finish(id,end))
        val csv = java.io.ByteArrayOutputStream()
        com.autoarchery.app.ui.metrics.SessionReport(repo.getSessionDetail(id)!!,true)
            .write(com.autoarchery.app.ui.metrics.ExportFormat.CSV,csv)
        val output = csv.toString("UTF-8")
        assertEquals(2,output.trim().lines().size)
        assertTrue(output.contains("'=A,Test"))
        repo.deleteLastShot(id)
        assertTrue(repo.finish(id,end))
        assertFalse(repo.finish(id,end))
        assertNull(repo.recordDetectedShot(id,0f,0f,.5f,end,"third"))
        repo.addNote(id,end,"first","A")
        repo.addNote(id,end,null,"B")
        repo.addNote(id,null,null,"C")
        val closed = repo.getSessionDetail(id)!!
        assertNotNull(closed.session.endedAt)
        assertEquals(3,closed.notes.size)
        assertEquals(1,closed.session.totalEnds)
        assertEquals("Indoor",closed.session.locationName)
        val other = repo.createSession(setup.copy(distanceM=50))
        db.trainingSessionDao().upsert(repo.getSession(other)!!.copy(startedAt=closed.session.startedAt+10))
        val next = repo.createSession(setup)
        db.trainingSessionDao().upsert(repo.getSession(next)!!.copy(startedAt=closed.session.startedAt+20))
        assertEquals(id,repo.getSessionDetail(next)!!.comparisonSession?.id)
    }
}
