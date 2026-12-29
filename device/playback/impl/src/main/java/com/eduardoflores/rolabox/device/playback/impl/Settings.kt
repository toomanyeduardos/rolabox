package com.eduardoflores.rolabox.device.playback.impl

import androidx.media3.common.Player
import com.eduardoflores.rolabox.common.userdata.api.Repeat
import com.eduardoflores.rolabox.common.userdata.api.Shuffle
import com.eduardoflores.rolabox.common.userdata.api.UserData
import com.eduardoflores.rolabox.device.playback.api.RepeatMode
import com.eduardoflores.rolabox.device.playback.local.api.ShuffledBy

/** The settings playback follows. */
internal data class Settings(val shuffle: Shuffle, val repeat: RepeatMode)

internal fun UserData?.toSettings() = Settings(
    shuffle = this?.shuffle ?: Shuffle.OFF,
    repeat = when (this?.repeat ?: Repeat.OFF) {
        Repeat.OFF -> RepeatMode.Off
        Repeat.ONE -> RepeatMode.One
        Repeat.ALL -> RepeatMode.All
    },
)

internal val Shuffle.shuffledBy: ShuffledBy?
    get() = when (this) {
        Shuffle.OFF -> null
        Shuffle.SONGS -> ShuffledBy.Songs
        Shuffle.ALBUMS -> ShuffledBy.Albums
    }

internal val RepeatMode.media3: Int
    get() = when (this) {
        RepeatMode.Off -> Player.REPEAT_MODE_OFF
        RepeatMode.One -> Player.REPEAT_MODE_ONE
        RepeatMode.All -> Player.REPEAT_MODE_ALL
    }
