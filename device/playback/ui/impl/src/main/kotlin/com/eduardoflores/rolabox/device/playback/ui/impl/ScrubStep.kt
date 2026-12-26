package com.eduardoflores.rolabox.device.playback.ui.impl

import kotlin.math.abs
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** How far one step of a slow turn moves the marker, in an item of up to [LongItem]. */
internal val FineStep: Duration = 1.seconds

/** The same in a longer item: still fine, and faster than holding ⏭ at an easy pace. */
internal val LongItemFineStep: Duration = 2.seconds

/** The longest item that a slow turn moves through by [FineStep]. */
internal val LongItem: Duration = 10.minutes

/** The steps the wheel reports for one step of a medium turn. More is a fast turn, and one is a slow turn. */
private const val MEDIUM_TURN_STEPS = 2

/** A medium turn reports 32 steps per rotation, so a rotation is 10 % of the item. */
private const val MEDIUM_STEPS_PER_ITEM = 320

/** A fast turn reports 48 steps per rotation, and 96 at its fastest, so a rotation is 20 % or 40 % of the item. */
private const val FAST_STEPS_PER_ITEM = 240

/**
 * How far a turn of [steps] moves the marker of scrub in an item of [duration], backward when [steps] is negative.
 * A slow turn is precise whatever the length. A faster one covers a share of the item, so a long episode is crossed in
 * about as many rotations as a short one, and never less than the slow turn's step.
 *
 * How fast the turn was is read from [steps], which have the wheel's acceleration in them.
 */
internal fun scrubDistance(steps: Int, duration: Duration): Duration {
    val fine = if (duration > LongItem) LongItemFineStep else FineStep
    val size = abs(steps)
    val step = when {
        size < MEDIUM_TURN_STEPS -> fine
        size == MEDIUM_TURN_STEPS -> maxOf(fine, duration / MEDIUM_STEPS_PER_ITEM)
        else -> maxOf(fine, duration / FAST_STEPS_PER_ITEM)
    }
    return step * steps
}
