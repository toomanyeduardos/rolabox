package com.eduardoflores.rolabox.common.designsystem.component

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.eduardoflores.rolabox.common.designsystem.R
import com.eduardoflores.rolabox.common.designsystem.theme.RolaboxMetal
import com.eduardoflores.rolabox.common.designsystem.theme.RolaboxTheme
import com.eduardoflores.rolabox.common.designsystem.theme.RolaboxType
import kotlin.math.roundToInt

private val BodyGutter = 14.dp
private val BodyTopGap = 8.dp
private val WheelGap = 24.dp
private val BezelWidth = 4.dp
private val BezelShape = RoundedCornerShape(14.dp)
private val ScreenShape = RoundedCornerShape(10.dp)
private val HeaderMinHeight = 28.dp
private val HeaderSlotWidth = 44.dp
private val HeaderPadding = 10.dp
private val HeaderRecordSize = 13.dp
private val BatteryWidth = 18.dp
private val BatteryHeight = 9.dp
private val BatteryStroke = 1.5.dp
private val BatteryInset = 1.dp
private val BatteryCorner = 2.dp
private val BatteryTipWidth = 2.dp
private val BatteryTipHeight = 4.dp
private val BatteryTipGap = 1.dp

/**
 * The device: the aluminum body, with the display on top and the [wheel] below it,
 * centered. The wheel keeps its size, and what it leaves is the display's. Put a [DeviceDisplay] in
 * [content] and give it `Modifier.weight(1f)`, so the display's height comes from this layout and not
 * from a number around its text. The body is edge to edge and pads for the system bars.
 *
 * [lift] moves the display and the wheel up together, by as much as it says, without changing their size or
 * their layout, while the metal stays where it is: the device moves up over the keyboard. The top of
 * the display may then leave the window.
 */
@Composable
fun DeviceBody(
    wheel: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    lift: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxSize()
            .brushedMetal()
            .statusBarsPadding()
            .navigationBarsPadding()
            .offset { IntOffset(0, -lift.roundToPx()) },
    ) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = BodyGutter, end = BodyGutter, top = BodyTopGap),
            content = content,
        )
        Box(Modifier.fillMaxWidth().padding(vertical = WheelGap), contentAlignment = Alignment.Center) { wheel() }
    }
}

/**
 * How long the display takes to go from one screen to another. The header's title changes
 * over it, and whoever slides the display's content uses it too, so the two move in step.
 */
const val DEVICE_TRANSITION_MILLIS = 300

/** The display's test tag, for an instrumented test that checks where it is, as over the keyboard. */
const val DEVICE_DISPLAY_TEST_TAG = "device_display"

/** The tag a UI test finds the title in the display's header by. */
const val DEVICE_TITLE_TEST_TAG = "device_title"

/** The record in the display's header. */
enum class DeviceRecord {
    /** Nothing is loaded. The record's place stays empty. */
    Hidden,

    /** What is loaded is paused. */
    Still,

    /** What is loaded is playing. */
    Spinning,
}

/**
 * The display of the device: a dark frame around a white screen that stays white in light and dark.
 * The screen has a header, with the [title] in the center, the battery on the right and the [record]
 * on the left, and [content] fills the rest. [batteryLevel] runs from 0 to 1.
 *
 * The [title] is one line, and one that doesn't fit ends in an ellipsis, so it never moves the record
 * or the battery. A new title fades in over [DEVICE_TRANSITION_MILLIS]. With the [record] hidden, its
 * place stays empty so the title stays centered. The header is as tall as its text needs, and grows
 * with the font scale.
 */
@Composable
fun DeviceDisplay(
    title: String,
    batteryLevel: Float,
    modifier: Modifier = Modifier,
    record: DeviceRecord = DeviceRecord.Hidden,
    content: @Composable () -> Unit,
) {
    val colors = RolaboxMetal.colors
    Box(
        modifier
            .testTag(DEVICE_DISPLAY_TEST_TAG)
            .fillMaxWidth()
            .clip(BezelShape)
            .background(colors.displayBezel)
            .padding(BezelWidth),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(ScreenShape)
                .background(colors.displayScreen),
        ) {
            DeviceHeader(title, batteryLevel, record)
            Box(Modifier.weight(1f).fillMaxWidth()) { content() }
        }
    }
}

@Composable
internal fun DeviceHeader(title: String, batteryLevel: Float, record: DeviceRecord) {
    val colors = RolaboxMetal.colors
    Column(Modifier.fillMaxWidth().background(colors.displayHeader)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = HeaderMinHeight).padding(horizontal = HeaderPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(HeaderSlotWidth), contentAlignment = Alignment.CenterStart) {
                if (record != DeviceRecord.Hidden) {
                    SpinningVinyl(
                        isPlaying = record == DeviceRecord.Spinning,
                        size = HeaderRecordSize * LocalDensity.current.fontScale,
                    )
                }
            }
            Crossfade(
                targetState = title,
                animationSpec = tween(DEVICE_TRANSITION_MILLIS),
                modifier = Modifier.weight(1f),
                label = "DeviceHeaderTitle",
            ) { shown ->
                Text(
                    text = shown,
                    style = RolaboxType.styles.displayTitle,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().testTag(DEVICE_TITLE_TEST_TAG),
                )
            }
            Box(Modifier.width(HeaderSlotWidth), contentAlignment = Alignment.CenterEnd) {
                DeviceBattery(batteryLevel)
            }
        }
        Box(Modifier.fillMaxWidth().heightIn(min = 1.dp).background(colors.displayRule))
    }
}

/** The battery in the display's header: an outline, a fill as wide as [level] (0 to 1), and a tip. */
@Composable
private fun DeviceBattery(level: Float) {
    val ink = RolaboxType.styles.displayTitle.color
    val clamped = level.coerceIn(0f, 1f)
    val description = stringResource(R.string.ds_battery_level, (clamped * PERCENT).roundToInt())
    Canvas(
        Modifier
            .width(BatteryWidth + BatteryTipGap + BatteryTipWidth)
            .heightIn(min = BatteryHeight)
            .semantics { contentDescription = description },
    ) {
        val stroke = BatteryStroke.toPx()
        val body = Size(BatteryWidth.toPx(), BatteryHeight.toPx())
        val top = (size.height - body.height) / 2f
        drawRoundRect(
            color = ink,
            topLeft = Offset(stroke / 2f, top + stroke / 2f),
            size = Size(body.width - stroke, body.height - stroke),
            cornerRadius = CornerRadius(BatteryCorner.toPx()),
            style = Stroke(stroke),
        )
        val inset = stroke + BatteryInset.toPx()
        drawRoundRect(
            color = ink,
            topLeft = Offset(inset, top + inset),
            size = Size((body.width - 2f * inset) * clamped, body.height - 2f * inset),
            cornerRadius = CornerRadius(1.dp.toPx()),
        )
        drawRoundRect(
            color = ink,
            topLeft = Offset(body.width + BatteryTipGap.toPx(), top + (body.height - BatteryTipHeight.toPx()) / 2f),
            size = Size(BatteryTipWidth.toPx(), BatteryTipHeight.toPx()),
            cornerRadius = CornerRadius(1.dp.toPx()),
        )
    }
}

private const val PERCENT = 100
private val DisplayPreviewMax = 160.dp
private val HeaderPreviewMax = 80.dp
private const val LONG_PREVIEW_TITLE = "The Northern Lights Philharmonic Orchestra and Chorus"

@Composable
private fun PreviewRows() {
    val styles = RolaboxType.styles
    Column(Modifier.padding(12.dp)) {
        listOf("Music", "Podcasts", "Audiobooks", "Settings").forEach { Text(it, style = styles.displayTitle) }
    }
}

@PreviewLightDark
@Composable
private fun DeviceBodyPreview() {
    RolaboxTheme {
        // A phone's height, so the display has what the wheel leaves. The preview has no screen to fill.
        Box(Modifier.heightIn(min = 760.dp)) {
            DeviceBody(wheel = { Wheel(onEvent = {}, clicks = false) }) {
                DeviceDisplay(title = "rolabox", batteryLevel = 0.7f, modifier = Modifier.weight(1f)) { PreviewRows() }
            }
        }
    }
}

// A keyboard 60dp taller than the space under the display: the device moves up those 60dp, and no more.
private val PreviewKeyboardHeight = 378.dp
private val PreviewLift = 60.dp

/**
 * The device moved up over the keyboard: the gray band is where the phone's keyboard is, which a
 * screenshot can't draw. The display's bottom edge is at the keyboard's top, the wheel is under it, and the top
 * of the display has left the window.
 */
@PreviewLightDark
@Composable
private fun DeviceBodyLiftedPreview() {
    RolaboxTheme {
        Box(Modifier.heightIn(min = 760.dp)) {
            DeviceBody(wheel = { Wheel(onEvent = {}, clicks = false) }, lift = PreviewLift) {
                DeviceDisplay(title = "Search", batteryLevel = 0.7f, modifier = Modifier.weight(1f)) { PreviewRows() }
            }
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .heightIn(min = PreviewKeyboardHeight)
                    .background(RolaboxMetal.colors.displayFill),
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun DeviceDisplayPreview() {
    RolaboxTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            DeviceDisplay(title = "Music", batteryLevel = 1f, modifier = Modifier.heightIn(max = DisplayPreviewMax)) {
                PreviewRows()
            }
            DeviceDisplay(
                title = "Now Playing",
                batteryLevel = 0.15f,
                modifier = Modifier.heightIn(
                    max = DisplayPreviewMax,
                ),
                record = DeviceRecord.Still,
            ) {
                PreviewRows()
            }
            DeviceDisplay(title = "Empty", batteryLevel = 0f, modifier = Modifier.heightIn(max = DisplayPreviewMax)) {
                PreviewRows()
            }
        }
    }
}

/** The header's cases: a short and a long title, and the record playing and paused. */
@PreviewLightDark
@Composable
private fun DeviceHeaderPreview() {
    RolaboxTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            HeaderPreviewDisplay(title = "Music", record = DeviceRecord.Hidden)
            HeaderPreviewDisplay(title = LONG_PREVIEW_TITLE, record = DeviceRecord.Spinning)
            HeaderPreviewDisplay(title = "Now Playing", record = DeviceRecord.Spinning)
            HeaderPreviewDisplay(title = "Now Playing", record = DeviceRecord.Still)
        }
    }
}

@Composable
private fun HeaderPreviewDisplay(title: String, record: DeviceRecord) {
    DeviceDisplay(
        title = title,
        batteryLevel = 0.7f,
        modifier = Modifier.heightIn(max = HeaderPreviewMax),
        record = record,
    ) {}
}
