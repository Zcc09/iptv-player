package com.zcc09.iptvplayer.ui

import android.view.KeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Ten-foot tokens for the TV tree.
 *
 * Everything here is derived from the palette in Theme.kt: surface steps for
 * hierarchy, and exactly one accent (`colorScheme.primary`) for focus and the
 * primary action. No private TV colours.
 */
val TvOverscanH = 48.dp
val TvOverscanV = 32.dp
val TvRailWidth = 236.dp

/** Two weights only: 400 body/meta, 500 title/label. */
val TvTitleStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Medium,
    fontSize = 30.sp,
    lineHeight = 36.sp
)
val TvSectionStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Medium,
    fontSize = 20.sp,
    lineHeight = 26.sp
)
val TvBodyStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Normal,
    fontSize = 19.sp,
    lineHeight = 26.sp
)
val TvBodyStrongStyle = TvBodyStyle.copy(fontWeight = FontWeight.Medium)
val TvMetaStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Normal,
    fontSize = 15.sp,
    lineHeight = 20.sp
)
val TvMetaStrongStyle = TvMetaStyle.copy(fontWeight = FontWeight.Medium)
val TvMonoStyle = TvMetaStyle.copy(fontFamily = FontFamily.Monospace)

/**
 * The one focus affordance in the ten-foot tree: a surface step plus a 2dp
 * accent outline. Nothing scales, so neighbours never shift under the D-pad.
 *
 * Activation is handled here (DPAD_CENTER / ENTER / gamepad A on key down) and
 * never through `clickable`, so a single OK press cannot fire twice. Touch tap
 * still works via pointerInput for the rare touch use of the TV layout.
 */
@Composable
fun TvFocusSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    restColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    focusedColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    restBorder: Color = MaterialTheme.colorScheme.outline,
    accent: Color = MaterialTheme.colorScheme.primary,
    onFocusChange: (Boolean) -> Unit = {},
    onSpecialKey: ((Int) -> Boolean)? = null,
    content: @Composable (focused: Boolean) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnFocus by rememberUpdatedState(onFocusChange)
    val currentSpecial by rememberUpdatedState(onSpecialKey)

    Surface(
        shape = shape,
        color = if (focused) focusedColor else restColor,
        border = BorderStroke(2.dp, if (focused) accent else restBorder),
        modifier = modifier
            .onFocusChanged {
                if (it.isFocused != focused) {
                    focused = it.isFocused
                    currentOnFocus(it.isFocused)
                }
            }
            .focusable()
            .onKeyEvent { event -> handleTvKey(event, currentOnClick, currentSpecial) }
            .pointerInput(Unit) { detectTapGestures(onTap = { currentOnClick() }) }
            .semantics { role = Role.Button }
    ) {
        content(focused)
    }
}

private fun handleTvKey(
    event: androidx.compose.ui.input.key.KeyEvent,
    onClick: () -> Unit,
    onSpecialKey: ((Int) -> Boolean)?
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val code = event.nativeKeyEvent.keyCode
    if (onSpecialKey?.invoke(code) == true) return true
    return when (code) {
        KeyEvent.KEYCODE_DPAD_CENTER,
        KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_NUMPAD_ENTER,
        KeyEvent.KEYCODE_BUTTON_A -> {
            onClick()
            true
        }
        else -> false
    }
}

/**
 * A ten-foot text action ("Play", "Add a playlist", "Try again").
 *
 * [primary] marks the one action a state is about; it is tinted with the
 * primary container and turns into the same loud focus treatment as every
 * other control when the D-pad lands on it.
 */
@Composable
fun TvActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    requester: FocusRequester? = null,
    leadingIcon: ImageVector? = null,
    onFocusChange: (Boolean) -> Unit = {},
    onSpecialKey: ((Int) -> Boolean)? = null
) {
    val cs = MaterialTheme.colorScheme
    TvFocusSurface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        modifier = (if (requester != null) Modifier.focusRequester(requester) else Modifier).then(modifier),
        restColor = if (primary) cs.primaryContainer else cs.surfaceVariant,
        focusedColor = cs.surfaceContainerHighest,
        restBorder = if (primary) cs.primary.copy(alpha = 0.55f) else cs.outline,
        onFocusChange = onFocusChange,
        onSpecialKey = onSpecialKey
    ) { focused ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 11.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (focused) cs.primary else cs.onSurface,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = label,
                style = TvBodyStrongStyle,
                color = when {
                    focused -> cs.onSurface
                    primary -> cs.onPrimaryContainer
                    else -> cs.onSurface
                },
                maxLines = 1
            )
        }
    }
}

/**
 * A channel's logo at ten-foot size, or a quiet monogram when the playlist
 * carries no logo (so the slot never shows a placeholder glyph).
 */
@Composable
fun TvChannelMark(
    name: String,
    logo: String,
    size: Dp,
    modifier: Modifier = Modifier
) {
    if (logo.isNotBlank()) {
        RemoteImage(url = logo, contentDescription = name, size = size, modifier = modifier)
    } else {
        Box(
            modifier = modifier
                .size(size)
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "·",
                style = TvSectionStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Compatible card used by the player OSD and the recordings list.
 *
 * Same focus affordance as [TvFocusSurface] (surface step + 2dp outline, no
 * scale) and the same signature the rest of the app compiles against.
 */
@Composable
fun TvFocusableCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onSpecialKey: ((Int) -> Boolean)? = null,
    shape: Shape = RoundedCornerShape(12.dp),
    focusedBorderColor: Color = MaterialTheme.colorScheme.primary,
    content: @Composable (isFocused: Boolean) -> Unit
) {
    TvFocusSurface(
        onClick = onClick,
        modifier = modifier,
        shape = shape,
        accent = focusedBorderColor,
        onSpecialKey = onSpecialKey,
        content = content
    )
}

/**
 * Compact label badge kept for the player OSD. The TV home does not use badges:
 * facts are plain text there.
 */
@Composable
fun TvBadge(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary
) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = color.copy(alpha = 0.25f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.7f)),
        modifier = modifier
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
        )
    }
}
