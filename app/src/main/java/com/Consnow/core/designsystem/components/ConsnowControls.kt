package com.Consnow.core.designsystem.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.Consnow.R
import com.Consnow.core.designsystem.theme.ConsnowPalette
import com.Consnow.core.designsystem.theme.ConsnowShape
import com.Consnow.core.designsystem.theme.ConsnowType
import com.Consnow.core.designsystem.theme.consnowPalette

// Shared building blocks for the redesigned screens. Kept deliberately small: a button,
// a text button, a labelled field, an inline notice, an icon tile and a back bar.

/** The one filled button per screen. 52 dp tall, full width by default, spinner while busy. */
@Composable
fun ConsnowPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val p = consnowPalette()
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(ConsnowShape.button),
        colors = ButtonDefaults.buttonColors(
            containerColor = p.accent,
            contentColor = p.onAccent,
            disabledContainerColor = if (loading) p.accent else p.text.copy(alpha = 0.10f),
            disabledContentColor = if (loading) p.onAccent else p.text.copy(alpha = 0.38f),
        ),
    ) {
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = p.onAccent)
        } else {
            Text(text, style = ConsnowType.button)
        }
    }
}

/** Secondary action: plain text in the accent colour, 48 dp touch target. */
@Composable
fun ConsnowTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color? = null,
    @DrawableRes icon: Int? = null,
) {
    val p = consnowPalette()
    val c = color ?: if (p.isDark) p.accentSoft else p.accent
    TextButton(onClick = onClick, modifier = modifier.heightIn(min = 48.dp)) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, tint = c, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = ConsnowType.button.copy(fontSize = ConsnowType.label.fontSize), color = c)
    }
}

/** Label above, outlined field below, optional helper/error line. */
@Composable
fun ConsnowField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    helper: String? = null,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val p = consnowPalette()
    Column(modifier.fillMaxWidth()) {
        Text(label, style = ConsnowType.label, color = p.textSecondary, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            isError = isError,
            modifier = Modifier.fillMaxWidth(),
            textStyle = ConsnowType.body.copy(color = p.text),
            shape = RoundedCornerShape(ConsnowShape.small),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            visualTransformation = visualTransformation,
            trailingIcon = trailingIcon,
            colors = fieldColors(p),
        )
        if (helper != null) {
            Text(
                helper,
                style = ConsnowType.supporting.copy(fontSize = ConsnowType.overline.fontSize),
                color = if (isError) p.error else p.textSecondary,
                modifier = Modifier.padding(start = 4.dp, top = 6.dp),
            )
        }
    }
}

@Composable
private fun fieldColors(p: ConsnowPalette) = OutlinedTextFieldDefaults.colors(
    focusedTextColor = p.text,
    unfocusedTextColor = p.text,
    focusedContainerColor = p.surface,
    unfocusedContainerColor = p.surface,
    errorContainerColor = p.surface,
    focusedBorderColor = p.accent,
    unfocusedBorderColor = p.fieldBorder,
    errorBorderColor = p.error,
    cursorColor = p.accent,
    errorCursorColor = p.error,
    focusedTrailingIconColor = p.textSecondary,
    unfocusedTrailingIconColor = p.textSecondary,
)

enum class NoticeKind { Error, Offline, Success }

/**
 * One-line feedback block (errors, offline, success). Offline is deliberately grey:
 * it isn't the user's mistake. Announced to screen readers when it appears.
 */
@Composable
fun InlineNotice(text: String, kind: NoticeKind, modifier: Modifier = Modifier) {
    val p = consnowPalette()
    val (icon, fg, bg) = when (kind) {
        NoticeKind.Error -> Triple(R.drawable.ic_cn_alert, p.error, p.errorTint)
        NoticeKind.Offline -> Triple(R.drawable.ic_cn_offline, p.textSecondary, p.text.copy(alpha = 0.06f))
        NoticeKind.Success -> Triple(R.drawable.ic_cn_check, p.activeText, p.active.copy(alpha = 0.12f))
    }
    Row(
        modifier
            .fillMaxWidth()
            .background(bg, RoundedCornerShape(ConsnowShape.small))
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = fg, modifier = Modifier.size(18.dp).padding(top = 1.dp))
        Text(text, style = ConsnowType.supporting, color = if (kind == NoticeKind.Offline) p.textSecondary else fg)
    }
}

/** 40 dp rounded tile holding a line icon; used for list items that explain something. */
@Composable
fun IconTile(@DrawableRes icon: Int, modifier: Modifier = Modifier, muted: Boolean = false) {
    val p = consnowPalette()
    Box(
        modifier
            .size(40.dp)
            .background(if (muted) p.text.copy(alpha = 0.06f) else p.accentTint, RoundedCornerShape(ConsnowShape.small)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = if (muted) p.textSecondary else p.accentSoft.takeIf { p.isDark } ?: p.accent, modifier = Modifier.size(22.dp))
    }
}

/** Plain back arrow row at the top of a full screen (no title bar needed on these screens). */
@Composable
fun BackBar(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val p = consnowPalette()
    Box(modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.CenterStart) {
        IconButton(onClick = onBack, modifier = Modifier.padding(start = 4.dp)) {
            Icon(painterResource(R.drawable.ic_cn_back), contentDescription = "Back", tint = p.text)
        }
    }
}
