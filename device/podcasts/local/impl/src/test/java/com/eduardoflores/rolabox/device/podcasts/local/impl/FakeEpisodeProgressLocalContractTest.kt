package com.eduardoflores.rolabox.device.podcasts.local.impl

import com.eduardoflores.rolabox.device.podcasts.testing.FakePodcastsLocalDataSource

/** The progress contract against the fake the repositories and the syncer are tested with. */
class FakeEpisodeProgressLocalContractTest : EpisodeProgressLocalContract() {
    override val local = FakePodcastsLocalDataSource()
    override val progress = local
}
