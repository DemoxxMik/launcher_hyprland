package com.example.launcher_hyprland.ui.widgets

import android.app.admin.DevicePolicyManager
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.launcher_hyprland.data.SleepTimer
import com.example.launcher_hyprland.ui.LauncherStyle
import com.example.launcher_hyprland.ui.LauncherTheme
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Les durées proposées, en minutes. « 1 » sert à tester. */
private val sleepChoices = listOf(15, 30, 45, 60, 1)

private const val ADMIN_EXPLANATION =
    "Pour verrouiller l'écran à la fin du minuteur, le launcher doit être administrateur de l'appareil. " +
        "Il ne demande que le droit de verrouiller."

/**
 * Widget « sommeil » : verrouille le téléphone après la durée choisie. Le widget ne compte rien
 * qui compte : il programme [SleepTimer] (une alarme système) et affiche le temps restant.
 * Les zones ne réagissent que si la case est active ([interactive]).
 */
@Composable
fun SleepWidget(interactive: Boolean, onLongClick: () -> Unit) {
    if (LocalInspectionMode.current) {
        // Aperçu d'Android Studio : état figé, aucun accès au système
        SleepContent(adminActive = true, remaining = null, interactive = false, onLongClick = onLongClick)
        return
    }

    val context = LocalContext.current
    val timer = remember { SleepTimer(context.applicationContext) }
    val remaining by remember { timer.remaining() }.collectAsStateWithLifecycle(initialValue = null)

    var adminActive by remember { mutableStateOf(timer.isAdminActive()) }
    // Revérifié au retour de l'écran d'autorisation, ou après un retrait dans les Paramètres
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { adminActive = timer.isAdminActive() }
    // Cet écran système doit être ouvert « pour un résultat » (il refuse de démarrer dans une nouvelle tâche)
    val adminLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        adminActive = timer.isAdminActive()
    }

    SleepContent(
        adminActive = adminActive,
        remaining = remaining,
        interactive = interactive,
        onLongClick = onLongClick,
        onAllow = {
            adminLauncher.launch(
                Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, timer.adminComponent)
                    .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, ADMIN_EXPLANATION),
            )
        },
        onStart = timer::start,
        onCancel = timer::cancel,
    )
}

@Composable
private fun SleepContent(
    adminActive: Boolean,
    remaining: Duration?,
    interactive: Boolean,
    onLongClick: () -> Unit,
    onAllow: () -> Unit = {},
    onStart: (Int) -> Unit = {},
    onCancel: () -> Unit = {},
) {
    when {
        !adminActive -> SleepColumn {
            MonoText(
                "autorise le verrouillage de l'écran",
                color = LauncherTheme.colors.muted,
                size = LauncherStyle.textSmall,
            )
            Pill("autoriser", on = true, enabled = interactive, onLongClick = onLongClick, onClick = onAllow)
        }

        remaining == null -> SleepColumn {
            MonoText("verrouiller dans (min)", color = LauncherTheme.colors.muted, size = LauncherStyle.textSmall)
            SleepChoices(interactive, onLongClick, onStart)
        }

        // En cours : le temps restant prend toute la place entre l'étiquette et « annuler »
        else -> Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(LauncherStyle.lineSpacing),
        ) {
            TileLabel("sommeil")
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                MonoText(
                    formatRemaining(remaining),
                    weight = LauncherStyle.weightHuge,
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth(),
                    autoSize = LauncherStyle.textBody to LauncherStyle.textHugeMax,
                )
            }
            Pill("annuler", on = false, enabled = interactive, onLongClick = onLongClick, onClick = onCancel)
        }
    }
}

/** Étiquette puis contenu, défilable si la case est trop petite. */
@Composable
private fun SleepColumn(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(LauncherStyle.lineSpacing),
    ) {
        TileLabel("sommeil")
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SleepChoices(interactive: Boolean, onLongClick: () -> Unit, onStart: (Int) -> Unit) {
    val gap = Arrangement.spacedBy(6.dp)
    FlowRow(horizontalArrangement = gap, verticalArrangement = gap) {
        for (minutes in sleepChoices) {
            Pill(
                label = minutes.toString(),
                on = false,
                enabled = interactive,
                onLongClick = onLongClick,
                onClick = { onStart(minutes) },
            )
        }
    }
}

/** 14 min 59,2 s → « 15:00 » : arrondi à la seconde supérieure, pour ne jamais afficher 00:00 en cours. */
private fun formatRemaining(left: Duration): String {
    val total = (left.inWholeMilliseconds + 999) / 1000
    return String.format(Locale.ROOT, "%02d:%02d", total / 60, total % 60)
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 180, heightDp = 140, showBackground = true, backgroundColor = 0xFF1E1E2E)
@Composable
private fun SleepWidgetPreview() {
    LauncherTheme { Box(Modifier.fillMaxSize().padding(12.dp)) { SleepWidget(interactive = false, onLongClick = {}) } }
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 180, heightDp = 140, showBackground = true, backgroundColor = 0xFF1E1E2E)
@Composable
private fun SleepRunningPreview() {
    LauncherTheme {
        Box(Modifier.fillMaxSize().padding(12.dp)) {
            SleepContent(adminActive = true, remaining = 14.minutes + 59.seconds, interactive = false, onLongClick = {})
        }
    }
}
