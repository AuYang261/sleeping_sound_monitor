package com.auyang.sleepsounds.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.auyang.sleepsounds.sleep.Stage
import com.auyang.sleepsounds.sleep.StageSpan
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SleepDaoTest {
    private lateinit var database: AppDatabase
    private lateinit var dao: SleepDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        dao = database.sleepDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `session with chunks and events survives round trip`() = runTest {
        val sessionId = dao.insertSession(session())
        dao.insertChunk(chunk(sessionId = sessionId))
        dao.insertEvent(event(sessionId = sessionId, startMs = 123_456, endMs = 126_456))

        assertEquals(1, dao.getSessions().size)
        assertEquals(1, dao.getChunks(sessionId).size)
        assertEquals(126_456, dao.getEvents(sessionId).single().endMs)
    }

    @Test
    fun `event replacement is atomic when an insert fails`() = runTest {
        val sessionId = dao.insertSession(session())
        val original = event(
            id = 1,
            sessionId = sessionId,
            startMs = 1_000,
            endMs = 2_000,
        )
        dao.insertEvent(original)
        val duplicateId = event(
            id = 9,
            sessionId = sessionId,
            startMs = 3_000,
            endMs = 4_000,
        )

        runCatching {
            dao.replaceEvents(
                sessionId = sessionId,
                events = listOf(duplicateId, duplicateId.copy(startMs = 5_000, endMs = 6_000)),
                thresholdLevel = 80,
            )
        }

        assertEquals(listOf(original), dao.getEvents(sessionId))
        assertEquals(50, dao.getSession(sessionId)?.thresholdLevel)
    }

    @Test
    fun `timestamps above eight hours round trip exactly`() = runTest {
        val sessionId = dao.insertSession(session(startedAtEpochMs = 10_000))
        val startMs = 8 * 60 * 60 * 1_000L + 123
        val eventId = dao.insertEvent(
            event(
                sessionId = sessionId,
                startMs = startMs,
                endMs = startMs + 5_000,
            ),
        )

        val restored = dao.getEvents(sessionId).single { it.id == eventId }

        assertEquals(startMs, restored.startMs)
        assertEquals(startMs + 5_000, restored.endMs)
    }

    @Test
    fun `deleting a session cascades to chunks and events`() = runTest {
        val sessionId = dao.insertSession(session())
        dao.insertChunk(chunk(sessionId = sessionId))
        dao.insertEvent(event(sessionId = sessionId))

        dao.deleteSession(sessionId)

        assertNull(dao.getSession(sessionId))
        assertEquals(emptyList<AudioChunkEntity>(), dao.getChunks(sessionId))
        assertEquals(emptyList<SoundEventEntity>(), dao.getEvents(sessionId))
    }

    @Test
    fun `chunk index is unique within a session`() = runTest {
        val firstSession = dao.insertSession(session())
        val secondSession = dao.insertSession(session(startedAtEpochMs = 20_000))
        dao.insertChunk(chunk(sessionId = firstSession, chunkIndex = 0))
        dao.insertChunk(chunk(sessionId = secondSession, chunkIndex = 0))

        val result = runCatching {
            dao.insertChunk(chunk(sessionId = firstSession, chunkIndex = 0))
        }

        assertEquals(true, result.isFailure)
        assertNotNull(dao.getSession(firstSession))
    }

    @Test
    fun `analysis error can be set and cleared without changing recording gaps`() = runTest {
        val sessionId = dao.insertSession(
            session(gapSummary = "麦克风中断"),
        )

        dao.updateAnalysisError(sessionId, "解码失败")

        assertEquals("解码失败", dao.getSession(sessionId)?.analysisError)
        assertEquals("麦克风中断", dao.getSession(sessionId)?.gapSummary)

        dao.updateAnalysisError(sessionId, null)

        assertNull(dao.getSession(sessionId)?.analysisError)
        assertEquals("麦克风中断", dao.getSession(sessionId)?.gapSummary)
    }

    @Test
    fun `new session defaults to five second continuous sound gap`() = runTest {
        val sessionId = dao.insertSession(session())

        assertEquals(5_000L, dao.getSession(sessionId)?.continuousSoundGapMs)
    }

    @Test
    fun `detection settings update together and survive fresh read`() = runTest {
        val sessionId = dao.insertSession(session())

        dao.updateDetectionSettings(
            sessionId = sessionId,
            thresholdLevel = 73,
            continuousSoundGapMs = 12_300,
        )

        val restored = dao.getSession(sessionId)
        assertEquals(73, restored?.thresholdLevel)
        assertEquals(12_300L, restored?.continuousSoundGapMs)
    }

    @Test fun sharedNightIsReplacedAtomicallyAndRemovedAfterLastRecording() = runTest {
        val a = dao.insertSession(session(0).copy(totalDurationMs = 120000))
        val b = dao.insertSession(session(120000).copy(totalDurationMs = 60000))
        val night = listOf(StageSpan(0, 0, 120000, Stage.LIGHT), StageSpan(0, 120000, 180000, Stage.AWAKE))
        dao.saveStages(a, night, null)
        assertEquals(night, dao.observeStages(b).first())
        val replacement = listOf(StageSpan(0, 0, 180000, Stage.DEEP))
        val blocked = runCatching { dao.saveStages(a, replacement, null) }
        assertNotNull(blocked.exceptionOrNull())
        assertEquals(night, dao.observeStages(a).first())
        dao.saveStages(a, replacement, 0)
        dao.deleteWithStages(a)
        assertEquals(replacement, dao.observeStages(b).first())
        dao.deleteWithStages(b)
        assertEquals(emptyList<Long>(), dao.overlappingRecords(0, 180000))
    }

    @Test fun migrateExistingRecordingToVersionFour() = runTest {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "stages-migration-test.db"
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name).allowMainThreadQueries().build()
        val id = db.sleepDao().insertSession(session())
        db.sleepDao().insertChunk(chunk(id))
        db.openHelper.writableDatabase.apply {
            execSQL("DROP TABLE sleep_stages")
            execSQL("DROP TABLE recording_tags")
            version = 3
        }
        db.close()
        val migrated = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals(1, migrated.sleepDao().getChunks(id).size)
            assertEquals(emptyList<Long>(), migrated.sleepDao().overlappingRecords(0, 1000))
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun `recording tags persist, filter tagged sessions, and cascade on delete`() = runTest {
        val tagged = dao.insertSession(session(startedAtEpochMs = 10_000))
        val plain = dao.insertSession(session(startedAtEpochMs = 20_000))
        val firstId = dao.insertTag(
            RecordingTagEntity(
                sessionId = tagged,
                timeMs = 90_000,
                name = "标签1",
                createdAtEpochMs = 100,
            ),
        )
        dao.insertTag(
            RecordingTagEntity(
                sessionId = tagged,
                timeMs = 30_000,
                name = "呼噜开始",
                createdAtEpochMs = 101,
            ),
        )

        assertEquals(listOf("呼噜开始", "标签1"), dao.getTags(tagged).map { it.name })
        assertEquals(listOf(tagged), dao.observeTaggedSessionIds().first())
        assertTrue(plain !in dao.observeTaggedSessionIds().first())

        dao.renameTag(firstId, "深呼吸")
        assertEquals("深呼吸", dao.getTags(tagged).last().name)

        dao.deleteWithStages(tagged)
        assertEquals(emptyList<RecordingTagEntity>(), dao.getTags(tagged))
        assertEquals(emptyList<Long>(), dao.observeTaggedSessionIds().first())
    }

    @Test
    fun `migrate existing recording to version five adds tags without data loss`() = runTest {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "tags-migration-test.db"
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .allowMainThreadQueries()
            .build()
        val id = db.sleepDao().insertSession(session())
        db.sleepDao().insertChunk(chunk(id))
        db.openHelper.writableDatabase.apply {
            execSQL("DROP TABLE recording_tags")
            version = 4
        }
        db.close()
        val migrated = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(AppDatabase.MIGRATION_4_5)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals(1, migrated.sleepDao().getChunks(id).size)
            assertEquals(emptyList<RecordingTagEntity>(), migrated.sleepDao().getTags(id))
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }

    private fun session(
        startedAtEpochMs: Long = 1_000,
        gapSummary: String = "",
    ) = SleepSessionEntity(
        startedAtEpochMs = startedAtEpochMs,
        state = SessionState.RECORDING,
        gapSummary = gapSummary,
    )

    private fun chunk(sessionId: Long, chunkIndex: Int = 0) = AudioChunkEntity(
        sessionId = sessionId,
        chunkIndex = chunkIndex,
        fileName = "chunk-$chunkIndex.m4a",
        startMs = chunkIndex * 600_000L,
        durationMs = 600_000,
    )

    private fun event(
        id: Long = 0,
        sessionId: Long,
        startMs: Long = 1_000,
        endMs: Long = 2_000,
    ) = SoundEventEntity(
        id = id,
        sessionId = sessionId,
        startMs = startMs,
        endMs = endMs,
        peakDbfs = -12f,
        analysisVersion = 1,
        userLabel = null,
    )
}
