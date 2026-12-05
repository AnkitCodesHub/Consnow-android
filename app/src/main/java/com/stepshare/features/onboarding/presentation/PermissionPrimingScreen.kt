package com.Consnow.features.onboarding.presentation

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.Consnow.R
import com.Consnow.features.connections.presentation.PrefsFlagStore
import com.Consnow.ui.components.ConsnowPrimaryButton
import com.Consnow.ui.components.ConsnowTextButton
import com.Consnow.ui.components.IconTile
import com.Consnow.ui.theme.ConsnowSpace
import com.Consnow.ui.theme.ConsnowType
import com.Consnow.ui.theme.consnowPalette

/**
 * What the app needs from Android, and whether it has it. No UI here, so the nav host and
 * MainActivity can ask the same questions.
 */
object AppPermissions {
    private const val PRIMED_KEY = "permissions_primed"

    /** The priming screen was finished or skipped once on this phone. */
    fun isPrimed(context: Context) = PrefsFlagStore(context, PRIMED_KEY).isSet()
    fun markPrimed(context: Context) = PrefsFlagStore(context, PRIMED_KEY).set()

    fun activityGranted(context: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    fun notificationsGranted(context: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun batteryUnrestricted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun allGranted(context: Context) = activityGranted(context) && notificationsGranted(context) && batteryUnrestricted(context)

    /** Runtime permissions still missing, in the order Home asks for them. */
    fun missingRuntime(context: Context): List<String> = buildList {
        if (!activityGranted(context)) add(Manifest.permission.ACTIVITY_RECOGNITION)
        if (!notificationsGranted(context)) add(Manifest.permission.POST_NOTIFICATIONS)
    }

    @SuppressLint("BatteryLife") // Consnow must keep counting steps and reporting status in the background
    fun batteryIntent(context: Context) =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).setData(Uri.parse("package:${context.packageName}"))
}

/**
 * Shown once, right after sign in / sign up, before Home asks Android for permissions.
 * Explains the three things and then runs the system prompts in one go:
 *   physical activity + notifications (one combined request), then battery.
 * "Not now" goes straight to Home; Home's existing request and the "Permission required"
 * pill still cover anything that was skipped.
 */
@Composable
fun PermissionPrimingScreen(onDone: () -> Unit) {
    val p = consnowPalette()
    val context = LocalContext.current

    // Re-read the real state whenever we come back from a system dialog or Settings
    var refresh by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) refresh++ }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    val activityOk = remember(refresh) { AppPermissions.activityGranted(context) }
    val notifOk = remember(refresh) { AppPermissions.notificationsGranted(context) }
    val batteryOk = remember(refresh) { AppPermissions.batteryUnrestricted(context) }
    var running by remember { mutableStateOf(false) }

    fun finish() {
        AppPermissions.markPrimed(context)
        onDone()
    }

    val batteryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { finish() }

    fun askBattery() {
        if (AppPermissions.batteryUnrestricted(context)) return finish()
        // Some phones don't have this screen; never get stuck here because of that
        runCatching { batteryLauncher.launch(AppPermissions.batteryIntent(context)) }.onFailure { finish() }
    }

    val runtimeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refresh++
        askBattery()
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(p.background).safeDrawingPadding()) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(horizontal = ConsnowSpace.screen),
        ) {
            Spacer(Modifier.height(56.dp))
            Text("ONE LAST STEP", style = ConsnowType.overline, color = p.textSecondary)
            Spacer(Modifier.height(ConsnowSpace.sm))
            Text(
                "Let Consnow keep your status fresh",
                style = ConsnowType.screenTitle,
                color = p.text,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(ConsnowSpace.sm))
            Text(
                "Android will ask about each of these next. Your activity is only shared with friends you connect with.",
                style = ConsnowType.body,
                color = p.textSecondary,
            )

            Spacer(Modifier.height(ConsnowSpace.xl))

            Need(R.drawable.ic_cn_steps, "Physical activity", "Required",
                "Counts your steps on this phone. Without it, friends see 0 steps.", activityOk)
            HorizontalDivider(color = p.divider, modifier = Modifier.padding(start = 56.dp))
            Need(R.drawable.ic_cn_bell, "Notifications", "Recommended",
                "Shows the step-tracking notification and lets you accept connect requests right away.", notifOk)
            HorizontalDivider(color = p.divider, modifier = Modifier.padding(start = 56.dp))
            Need(R.drawable.ic_cn_battery, "Unrestricted battery", "Recommended",
                "Stops Android from pausing Consnow, so friends don't see an old status.", batteryOk)

            Spacer(Modifier.height(ConsnowSpace.xxl))
            Spacer(Modifier.weight(1f))

            val allOk = activityOk && notifOk && batteryOk
            ConsnowPrimaryButton(
                text = if (allOk) "Done" else "Continue",
                loading = running,
                onClick = {
                    if (allOk) return@ConsnowPrimaryButton finish()
                    running = true
                    val missing = AppPermissions.missingRuntime(context)
                    if (missing.isEmpty()) askBattery() else runtimeLauncher.launch(missing.toTypedArray())
                },
            )
            Spacer(Modifier.height(ConsnowSpace.sm))
            ConsnowTextButton(
                text = "Not now",
                onClick = { finish() },
                color = p.textSecondary,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "You can change these any time in Android Settings.",
                style = ConsnowType.supporting.copy(fontSize = ConsnowType.overline.fontSize),
                color = p.textSecondary,
                modifier = Modifier.fillMaxWidth().padding(top = ConsnowSpace.xs, bottom = ConsnowSpace.lg),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

@Composable
private fun Need(@DrawableRes icon: Int, title: String, tag: String, body: String, granted: Boolean) {
    val p = consnowPalette()
    Row(
        Modifier.fillMaxWidth().padding(vertical = ConsnowSpace.lg),
        horizontalArrangement = Arrangement.spacedBy(ConsnowSpace.lg),
    ) {
        IconTile(icon, muted = granted)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = ConsnowType.itemTitle, color = p.text, modifier = Modifier.weight(1f))
                if (granted) {
                    // Status is a word plus an icon, never colour alone
                    Icon(painterResource(R.drawable.ic_cn_check), contentDescription = null, tint = p.activeText, modifier = Modifier.size(16.dp))
                    Text(" Allowed", style = ConsnowType.label, color = p.activeText)
                } else {
                    Text(tag, style = ConsnowType.label, color = if (tag == "Required") (if (p.isDark) p.accentSoft else p.accent) else p.textSecondary)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(body, style = ConsnowType.supporting, color = p.textSecondary)
        }
    }
}
