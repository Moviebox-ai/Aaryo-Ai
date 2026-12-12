package com.example.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UsageStatsAtomicityTest {
    private lateinit var database: AaryoDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AaryoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun incrementsPreserveIndependentTotalsAndInitializeNewDay() = runBlocking {
        val dao = database.dailyUsageDao()
        val date = "2026-12-12"

        dao.recordMessage(date, 100L)
        dao.recordMessage(date, 200L)
        dao.recordVoiceCommand(date, 300L)
        dao.recordAgentAction(date, 400L)
        dao.recordAgentAction(date, 500L)

        val usage = dao.getDay(date)
        assertEquals(2, usage?.messagesSent)
        assertEquals(1, usage?.voiceCommands)
        assertEquals(2, usage?.agentActions)
        assertEquals(500L, usage?.lastUpdatedMillis)
    }
}
