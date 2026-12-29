package com.eduardoflores.rolabox.device.podcasts.local.impl

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.eduardoflores.rolabox.common.sync.testing.FakeLastWriteWins
import com.eduardoflores.rolabox.common.testing.FakeNonFatalReport
import com.eduardoflores.rolabox.device.podcasts.local.api.EpisodeProgressLocalDataSource
import com.eduardoflores.rolabox.device.podcasts.local.api.PodcastsLocalDataSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The progress contract against the Room database, in memory. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class RoomEpisodeProgressLocalContractTest : EpisodeProgressLocalContract() {
    private val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        PodcastsDatabase::class.java,
    ).allowMainThreadQueries().build()
    private val dispatcher = UnconfinedTestDispatcher()
    private val report = FakeNonFatalReport()

    override val local: PodcastsLocalDataSource =
        RoomPodcastsLocalDataSource(database.podcastsDao(), dispatcher, report, FakeLastWriteWins())
    override val progress: EpisodeProgressLocalDataSource = RoomEpisodeProgressLocalDataSource(
        database.progressDao(),
        database.progressSyncDao(),
        dispatcher,
        report,
        FakeLastWriteWins(),
    )

    @After
    fun closeDatabase() = database.close()
}
