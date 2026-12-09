package com.Consnow.features.connections.presentation

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.Consnow.R
import com.Consnow.core.common.OFFLINE_MESSAGE
import com.Consnow.features.connections.domain.model.ConnectionsState
import com.Consnow.core.designsystem.components.ConsnowPrimaryButton
import com.Consnow.core.designsystem.components.ConsnowTextButton
import com.Consnow.core.designsystem.components.InlineNotice
import com.Consnow.core.designsystem.components.NoticeKind
import com.Consnow.core.designsystem.theme.ConsnowShape
import com.Consnow.core.designsystem.theme.ConsnowSpace
import com.Consnow.core.designsystem.theme.ConsnowType
import com.Consnow.core.designsystem.theme.consnowPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.Consnow.features.watchers.presentation.ViewsNotice

private const val CODE_LENGTH = 6

/** Keeps only letters and digits, upper-cased, max 6: typing, pasting "k7q 2xm" or a whole message all work. */
internal fun cleanCode(raw: String): String =
    raw.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(CODE_LENGTH)

/**
 * Add a friend, as a bottom sheet over Home (replaces the full Connect screen).
 * Uses the same ConnectionsViewModel.connect(code) as before; the server rules are unchanged
 * (a disconnected friend's code sends a request, a recent decline shows the cooldown text).
 *
 * Feedback is only shown for an attempt made in this sheet, so an old error or success
 * from the shared ViewModel never greets the user when the sheet opens.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddFriendSheet(
    state: ConnectionsState,
    onConnect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val p = consnowPalette()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current

    var code by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }   // an attempt was made in this sheet
    var sawLoading by remember { mutableStateOf(false) }   // …and the ViewModel has picked it up
    var copied by remember { mutableStateOf(false) }

    val busy = submitted && state.isLoading
    LaunchedEffect(busy) { if (busy) sawLoading = true }
    val finished = submitted && sawLoading && !state.isLoading
    val error = if (finished) state.error else null
    val success = if (finished && state.connectSuccess) state.connectSuccessText else null
    // The cooldown answer comes back as a "success" but means "not now"
    val softNo = success?.contains("declined", ignoreCase = true) == true

    fun close() {
        scope.launch { sheetState.hide() }.invokeOnCompletion { if (!sheetState.isVisible) onDismiss() }
    }

    fun submit() {
        if (code.length != CODE_LENGTH || busy) return
        focusManager.clearFocus()
        submitted = true
        sawLoading = false
        onConnect(code)
    }

    // Connected or request sent: show it for a moment, then get out of the way
    LaunchedEffect(success) {
        if (success != null && !softNo) {
            delay(1_400)
            close()
        }
    }
    LaunchedEffect(copied) {
        if (copied) { delay(2_000); copied = false }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = ConsnowShape.sheet, topEnd = ConsnowShape.sheet),
        containerColor = p.surface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = p.divider) },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = ConsnowSpace.screen)
                .padding(bottom = ConsnowSpace.xl),
        ) {
            // One-time "friends can see when you view their profile" notice (was on Connect)
            ViewsNotice(modifier = Modifier.fillMaxWidth().padding(bottom = ConsnowSpace.md))

            Text("Add a friend", style = ConsnowType.sheetTitle, color = p.text)
            Spacer(Modifier.height(6.dp))
            Text(
                "Enter the 6-character code from your friend's Consnow app.",
                style = ConsnowType.supporting,
                color = p.textSecondary,
            )

            Spacer(Modifier.height(ConsnowSpace.xl))

            CodeInput(
                value = code,
                onValueChange = {
                    code = cleanCode(it)
                    if (submitted) { submitted = false; sawLoading = false } // editing clears old feedback
                },
                isError = error != null && error != OFFLINE_MESSAGE,
                onDone = { submit() },
            )

            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Letters and numbers only",
                    style = ConsnowType.supporting.copy(fontSize = 12.sp),
                    color = p.textSecondary,
                    modifier = Modifier.weight(1f).padding(start = 4.dp),
                )
                ConsnowTextButton(
                    text = "Paste",
                    icon = R.drawable.ic_cn_paste,
                    onClick = {
                        clipboard.getText()?.text?.let { pasted ->
                            code = cleanCode(pasted)
                            submitted = false
                        }
                    },
                )
            }

            when {
                error != null -> {
                    Spacer(Modifier.height(ConsnowSpace.sm))
                    InlineNotice(error, if (error == OFFLINE_MESSAGE) NoticeKind.Offline else NoticeKind.Error)
                }
                success != null -> {
                    Spacer(Modifier.height(ConsnowSpace.sm))
                    InlineNotice(success, if (softNo) NoticeKind.Offline else NoticeKind.Success)
                }
            }

            Spacer(Modifier.height(ConsnowSpace.lg))

            // Consent, said once, right where the decision is made
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(p.inset, RoundedCornerShape(ConsnowShape.small))
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(ConsnowSpace.md),
            ) {
                Icon(painterResource(R.drawable.ic_cn_shield), contentDescription = null,
                    tint = if (p.isDark) p.accentSoft else p.accent, modifier = Modifier.size(20.dp))
                Text(
                    "You'll both see each other's steps, movement and phone lock status. Either of you can disconnect at any time.",
                    style = ConsnowType.supporting,
                    color = p.textSecondary,
                )
            }

            Spacer(Modifier.height(ConsnowSpace.lg))
            ConsnowPrimaryButton(
                text = "Connect",
                onClick = { submit() },
                enabled = code.length == CODE_LENGTH,
                loading = busy,
            )

            if (state.myConnectionCode.isNotBlank()) {
                Spacer(Modifier.height(ConsnowSpace.xl))
                HorizontalDivider(color = p.divider)
                Spacer(Modifier.height(ConsnowSpace.lg))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (copied) "Copied" else "Your code",
                            style = ConsnowType.label,
                            color = if (copied) p.activeText else p.textSecondary,
                        )
                        Text(
                            state.myConnectionCode,
                            style = ConsnowType.code.copy(letterSpacing = 3.sp, fontFamily = FontFamily.Monospace),
                            color = p.text,
                            modifier = Modifier.semantics { contentDescription = "Your code: " + state.myConnectionCode.toList().joinToString(" ") },
                        )
                    }
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(state.myConnectionCode))
                        copied = true
                    }) {
                        Icon(painterResource(R.drawable.ic_cn_copy), contentDescription = "Copy your code", tint = p.textSecondary)
                    }
                    IconButton(onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "Add me on Consnow with my code: ${state.myConnectionCode}")
                        }
                        runCatching { context.startActivity(Intent.createChooser(send, "Share your code")) }
                    }) {
                        Icon(painterResource(R.drawable.ic_cn_share), contentDescription = "Share your code", tint = p.textSecondary)
                    }
                }
            }
        }
    }
}

/**
 * Six boxes backed by one text field, so the keyboard, paste, backspace and screen
 * readers all behave like a normal input. The box for the next character is highlighted.
 */
@Composable
private fun CodeInput(value: String, onValueChange: (String) -> Unit, isError: Boolean, onDone: () -> Unit) {
    val p = consnowPalette()
    var focused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        cursorBrush = SolidColor(p.accent),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            autoCorrect = false,
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged { focused = it.isFocused }
            .semantics { contentDescription = "Friend's code, 6 characters" },
        // The boxes draw the characters themselves (the usual one-time-code pattern),
        // so the inner text field isn't placed.
        decorationBox = { _ ->
            Row(horizontalArrangement = Arrangement.spacedBy(ConsnowSpace.sm)) {
                repeat(CODE_LENGTH) { i ->
                    val ch = value.getOrNull(i)
                    val current = focused && (i == value.length || (i == CODE_LENGTH - 1 && value.length == CODE_LENGTH))
                    val borderColor = when {
                        isError -> p.error
                        current -> p.accent
                        else -> p.fieldBorder
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .height(56.dp)
                            .background(p.inset, RoundedCornerShape(ConsnowShape.small))
                            .border(if (current || isError) 2.dp else 1.dp, borderColor, RoundedCornerShape(ConsnowShape.small)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            ch?.toString() ?: "",
                            style = ConsnowType.code.copy(textAlign = TextAlign.Center),
                            color = p.text,
                        )
                    }
                }
            }
        },
    )
}
