package com.Consnow.features.auth.presentation

import com.Consnow.core.common.OFFLINE_MESSAGE
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.Consnow.R
import com.Consnow.core.designsystem.components.BackBar
import com.Consnow.core.designsystem.components.ConsnowField
import com.Consnow.core.designsystem.components.ConsnowPrimaryButton
import com.Consnow.core.designsystem.components.ConsnowTextButton
import com.Consnow.core.designsystem.components.InlineNotice
import com.Consnow.core.designsystem.components.NoticeKind
import com.Consnow.core.designsystem.theme.ConsnowSpace
import com.Consnow.core.designsystem.theme.ConsnowType
import com.Consnow.core.designsystem.theme.consnowPalette

/**
 * Create account / Sign in (one screen, two modes). Same AuthViewModel calls as before:
 * register(name, email, password) and login(email, password).
 *
 * @param startInRegister which mode the screen opens in (Welcome decides)
 * @param onBack          back to Welcome; null hides the back arrow
 */
@Composable
fun AuthScreen(
    viewModel: AuthViewModel,
    startInRegister: Boolean = false,
    onBack: (() -> Unit)? = null,
) {
    val state by viewModel.state.collectAsState()
    val p = consnowPalette()
    var isRegister by rememberSaveable { mutableStateOf(startInRegister) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    val canSubmit = !state.isLoading && email.isNotBlank() && password.isNotBlank() && (!isRegister || name.isNotBlank())
    fun submit() {
        if (!canSubmit) return
        focusManager.clearFocus()
        if (isRegister) viewModel.register(name, email, password) else viewModel.login(email, password)
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(p.background).safeDrawingPadding().imePadding()) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight),
        ) {
            if (onBack != null) BackBar(onBack) else Spacer(Modifier.height(56.dp))

            Column(Modifier.padding(horizontal = ConsnowSpace.screen)) {
                Spacer(Modifier.height(ConsnowSpace.sm))
                Text(
                    if (isRegister) "Create your account" else "Welcome back",
                    style = ConsnowType.screenTitle,
                    color = p.text,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(ConsnowSpace.sm))
                Text(
                    if (isRegister) "Friends see your name when you connect." else "Sign in to see how your people are doing.",
                    style = ConsnowType.body,
                    color = p.textSecondary,
                )

                Spacer(Modifier.height(28.dp))

                AnimatedVisibility(visible = isRegister) {
                    Column {
                        ConsnowField(
                            label = "Name",
                            value = name,
                            onValueChange = { name = it },
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                        )
                        Spacer(Modifier.height(ConsnowSpace.lg))
                    }
                }

                ConsnowField(
                    label = "Email",
                    value = email,
                    onValueChange = { email = it },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                )
                Spacer(Modifier.height(ConsnowSpace.lg))
                ConsnowField(
                    label = "Password",
                    value = password,
                    onValueChange = { password = it },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                painterResource(if (showPassword) R.drawable.ic_cn_eye_off else R.drawable.ic_cn_eye),
                                contentDescription = if (showPassword) "Hide password" else "Show password",
                            )
                        }
                    },
                )

                state.error?.let { error ->
                    Spacer(Modifier.height(ConsnowSpace.lg))
                    InlineNotice(
                        text = error,
                        // Offline isn't the user's mistake: grey, not red
                        kind = if (error == OFFLINE_MESSAGE) NoticeKind.Offline else NoticeKind.Error,
                    )
                }

                Spacer(Modifier.height(ConsnowSpace.xl))
                ConsnowPrimaryButton(
                    text = if (isRegister) "Create account" else "Sign in",
                    onClick = { submit() },
                    enabled = canSubmit,
                    loading = state.isLoading,
                )
            }

            Spacer(Modifier.weight(1f))

            ConsnowTextButton(
                text = if (isRegister) "Already have an account? Sign in" else "New here? Create an account",
                onClick = {
                    isRegister = !isRegister
                    viewModel.clearError()
                },
                modifier = Modifier.fillMaxWidth().padding(vertical = ConsnowSpace.sm),
            )
        }
    }
}
