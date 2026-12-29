package com.eduardoflores.rolabox.device.podcasts.network.impl.di

import com.eduardoflores.rolabox.device.podcasts.network.api.AudioNetworkDataSource
import com.eduardoflores.rolabox.device.podcasts.network.api.ConnectionNetworkDataSource
import com.eduardoflores.rolabox.device.podcasts.network.api.DirectoryNetworkDataSource
import com.eduardoflores.rolabox.device.podcasts.network.api.EpisodeOrdersNetworkDataSource
import com.eduardoflores.rolabox.device.podcasts.network.api.EpisodeProgressNetworkDataSource
import com.eduardoflores.rolabox.device.podcasts.network.api.FeedNetworkDataSource
import com.eduardoflores.rolabox.device.podcasts.network.api.FollowsNetworkDataSource
import com.eduardoflores.rolabox.device.podcasts.network.api.ImageNetworkDataSource
import com.eduardoflores.rolabox.device.podcasts.network.impl.ConnectivityConnectionNetworkDataSource
import com.eduardoflores.rolabox.device.podcasts.network.impl.DeviceCountry
import com.eduardoflores.rolabox.device.podcasts.network.impl.DirectorySearchUrl
import com.eduardoflores.rolabox.device.podcasts.network.impl.FirestoreEpisodeOrdersNetworkDataSource
import com.eduardoflores.rolabox.device.podcasts.network.impl.FirestoreEpisodeProgressNetworkDataSource
import com.eduardoflores.rolabox.device.podcasts.network.impl.FirestoreFollowsNetworkDataSource
import com.eduardoflores.rolabox.device.podcasts.network.impl.HttpsFirstInterceptor
import com.eduardoflores.rolabox.device.podcasts.network.impl.ITunesDirectoryNetworkDataSource
import com.eduardoflores.rolabox.device.podcasts.network.impl.OkHttpAudioNetworkDataSource
import com.eduardoflores.rolabox.device.podcasts.network.impl.OkHttpImageNetworkDataSource
import com.eduardoflores.rolabox.device.podcasts.network.impl.PodcastsClient
import com.eduardoflores.rolabox.device.podcasts.network.impl.RssFeedNetworkDataSource
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

@Module
@InstallIn(SingletonComponent::class)
abstract class PodcastsNetworkModule {
    @Binds
    internal abstract fun bindsDirectoryNetworkDataSource(
        dataSource: ITunesDirectoryNetworkDataSource,
    ): DirectoryNetworkDataSource

    @Binds
    internal abstract fun bindsFeedNetworkDataSource(dataSource: RssFeedNetworkDataSource): FeedNetworkDataSource

    @Binds
    internal abstract fun bindsConnectionNetworkDataSource(
        dataSource: ConnectivityConnectionNetworkDataSource,
    ): ConnectionNetworkDataSource

    // Firestore comes from :common:firestore, and is created only when a sync calls this.
    @Binds
    internal abstract fun bindsFollowsNetworkDataSource(
        dataSource: FirestoreFollowsNetworkDataSource,
    ): FollowsNetworkDataSource

    @Binds
    internal abstract fun bindsEpisodeOrdersNetworkDataSource(
        dataSource: FirestoreEpisodeOrdersNetworkDataSource,
    ): EpisodeOrdersNetworkDataSource

    @Binds
    internal abstract fun bindsEpisodeProgressNetworkDataSource(
        dataSource: FirestoreEpisodeProgressNetworkDataSource,
    ): EpisodeProgressNetworkDataSource

    @Binds
    internal abstract fun bindsImageNetworkDataSource(dataSource: OkHttpImageNetworkDataSource): ImageNetworkDataSource

    @Binds
    internal abstract fun bindsAudioNetworkDataSource(dataSource: OkHttpAudioNetworkDataSource): AudioNetworkDataSource

    internal companion object {
        private val CONNECT_TIMEOUT = 15.seconds

        // Between two reads of a body, so that a feed of thousands of items may take as long as it streams.
        private val READ_TIMEOUT = 30.seconds

        @Provides
        @DirectorySearchUrl
        fun providesDirectorySearchUrl(): HttpUrl = "https://itunes.apple.com/search".toHttpUrl()

        @Provides
        fun providesDeviceCountry(): DeviceCountry = DeviceCountry.FromLocale

        /**
         * The podcasts' client, for the directory, the feeds, their images and the audio check. It sends nothing of its
         * own, and keeps no cookies. An `http://` URL is tried as HTTPS first.
         */
        @Provides
        @Singleton
        @PodcastsClient
        fun providesPodcastsClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT.toJavaDuration())
            .readTimeout(READ_TIMEOUT.toJavaDuration())
            .addInterceptor(HttpsFirstInterceptor())
            .build()
    }
}
