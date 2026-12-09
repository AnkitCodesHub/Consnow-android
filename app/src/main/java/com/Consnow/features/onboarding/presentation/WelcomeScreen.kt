package com.Consnow.features.onboarding.presentation

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.Consnow.R
import com.Consnow.core.designsystem.components.ConsnowPrimaryButton
import com.Consnow.core.designsystem.components.ConsnowTextButton
import com.Consnow.core.designsystem.components.IconTile
import com.Consnow.core.designsystem.theme.ConsnowSpace
import com.Consnow.core.designsystem.theme.ConsnowType
import com.Consnow.core.designsystem.theme.consnowPalette

/**
 * First screen for anyone who isn't signed in.
 * Says what Consnow is and, before anything else, how consent works.
 */
@Composable
fun WelcomeScreen(
    onCreateAccount: () -> Unit,
    onSignIn: () -> Unit,
) {
    val p = consnowPalette()
    // Scrolls on small phones / large font sizes; on normal phones the buttons sit at the bottom.
    BoxWithConstraints(Modifier.fillMaxSize().background(p.background).safeDrawingPadding()) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .heightIn(min = maxHeight)
            .padding(horizontal = ConsnowSpace.screen),
    ) {
        Spacer(Modifier.height(40.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.ic_consnow_logo), contentDescription = null, modifier = Modifier.size(36.dp))
            Spacer(Modifier.width(10.dp))
            Text("Consnow", style = ConsnowType.itemTitle.copy(fontSize = 18.sp), color = p.text)
        }

        Spacer(Modifier.height(40.dp))

        Text(
            "Stay close to your people, with their consent.",
            style = ConsnowType.screenTitle,
            color = p.text,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(ConsnowSpace.md))
        Text(
            "Share your steps, movement and phone activity with the friends you choose, and see theirs.",
            style = ConsnowType.body,
            color = p.textSecondary,
        )

        Spacer(Modifier.height(ConsnowSpace.xxl))

        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Promise(R.drawable.ic_cn_users, "Mutual by design", "You both share, or neither of you does.")
            Promise(R.drawable.ic_cn_eye, "Nothing hidden", "Friends can see when you open their profile, and you can see when they open yours.")
            Promise(R.drawable.ic_cn_shield, "You stay in control", "Disconnect anyone in one tap. Their access stops at once.")
        }

        Spacer(Modifier.height(ConsnowSpace.xxl))
        Spacer(Modifier.weight(1f))

        ConsnowPrimaryButton(text = "Create account", onClick = onCreateAccount)
        Spacer(Modifier.height(ConsnowSpace.sm))
        ConsnowTextButton(
            text = "I already have an account",
            onClick = onSignIn,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(ConsnowSpace.lg))
    }
    }
}

@Composable
private fun Promise(@DrawableRes icon: Int, title: String, body: String) {
    val p = consnowPalette()
    Row(horizontalArrangement = Arrangement.spacedBy(ConsnowSpace.lg)) {
        IconTile(icon)
        Column(Modifier.weight(1f)) {
            Text(title, style = ConsnowType.itemTitle, color = p.text)
            Spacer(Modifier.height(2.dp))
            Text(body, style = ConsnowType.supporting, color = p.textSecondary)
        }
    }
}
