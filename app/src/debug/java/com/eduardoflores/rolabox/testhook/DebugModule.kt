package com.eduardoflores.rolabox.testhook

import com.eduardoflores.rolabox.common.util.ProcessStartTask
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** What only debug builds do at the start of the process. */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class DebugModule {
    @Binds
    @IntoSet
    abstract fun bindsNoAccountLaunch(task: NoAccountLaunch): ProcessStartTask

    @Binds
    @IntoSet
    abstract fun bindsStrictModeLogging(task: StrictModeLogging): ProcessStartTask
}
