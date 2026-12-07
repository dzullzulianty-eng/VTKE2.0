package org.vita3k.emulator.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import org.vita3k.emulator.R
import org.vita3k.emulator.data.AppInfo
import org.vita3k.emulator.data.FirmwareInstallState

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun AttackOnTitanDashboard(
    initialized: Boolean,
    loading: Boolean,
    app: AppInfo?,
    firmwareInstallState: FirmwareInstallState,
    missingFirmwareLabelResIds: List<Int>,
    onLaunch: (AppInfo) -> Unit,
    onImportGameZip: () -> Unit,
    onOpenGameSettings: (AppInfo) -> Unit,
    onInstallFirmware: () -> Unit
) {
    val background = Color(0xFF0A1016)
    val accent = Color(0xFFB65A43)
    val hasFirmware = firmwareInstallState.hasRequiredComponents

    Scaffold(
        containerColor = background,
        topBar = {
            TopAppBar(
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text("A.O.T. // WINGS OF FREEDOM", fontWeight = FontWeight.Bold)
                        Text(
                            "VITA3K ANDROID • SINGLE-GAME EDITION",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = background,
                    titleContentColor = Color(0xFFF3F0E8)
                )
            )
        }
    ) { contentPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF18232A), background, Color(0xFF080C11))
                    )
                )
                .padding(contentPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = Color(0xFF18242C)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF29343A), Color(0xFF172028), Color(0xFF281A1A))
                                )
                            )
                            .padding(24.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "DEDICATED COMPATIBILITY BUILD",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFD69A78),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "ATTACK ON",
                                color = Color(0xFFF3F0E8),
                                fontSize = 30.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                "TITAN",
                                color = Color(0xFFF3F0E8),
                                fontSize = 54.sp,
                                lineHeight = 56.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                "WINGS OF FREEDOM",
                                color = Color(0xFFD69A78),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "One game. One focused launcher. Game-specific settings and compatibility work.",
                                color = Color(0xFFBBC4C8),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }

                if (loading) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF17212A)
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            Text("Preparing Vita3K game library…", color = Color(0xFFE8E9E6))
                        }
                    }
                } else if (!initialized) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF38211F)
                    ) {
                        Text(
                            "Vita3K could not initialise. Open the diagnostic report before importing a game.",
                            modifier = Modifier.padding(18.dp),
                            color = Color(0xFFFFDAD2)
                        )
                    }
                } else if (app == null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0xFF17212A)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                "GAME NOT INSTALLED",
                                color = Color(0xFFD69A78),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Select one ZIP containing your own supported, decrypted PS Vita game dump.",
                                color = Color(0xFFE8E9E6),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                "The ZIP is checked for the game's param.sfo and regional Title ID before Vita3K is asked to install it.",
                                color = Color(0xFFB7C0C5),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Button(
                                onClick = onImportGameZip,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = accent)
                            ) {
                                Text("IMPORT ATTACK ON TITAN ZIP", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0xFF17212A)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                app.iconFile?.let { iconFile ->
                                    AsyncImage(
                                        model = iconFile,
                                        contentDescription = "Attack on Titan game icon",
                                        modifier = Modifier
                                            .size(76.dp)
                                            .clip(RoundedCornerShape(14.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        "ATTACK ON TITAN",
                                        color = Color(0xFFF3F0E8),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        app.titleId,
                                        color = Color(0xFFD69A78),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Text(
                                        "Compatibility: ${stringResource(app.compatibility.labelResId)}",
                                        color = Color(0xFFBBC4C8),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            Button(
                                onClick = { onLaunch(app) },
                                enabled = hasFirmware,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = accent)
                            ) {
                                Text("PLAY GAME", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onImportGameZip,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("IMPORT / UPDATE GAME ZIP")
                            }
                            OutlinedButton(
                                onClick = { onOpenGameSettings(app) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("ATTACK ON TITAN SETTINGS")
                            }
                        }
                    }
                }

                if (!hasFirmware) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF3A2C1B)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "PS VITA FIRMWARE REQUIRED",
                                color = Color(0xFFFFD9A6),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Vita3K still needs the system firmware components below. They are not part of the game ZIP and must come from your own console / official firmware files.",
                                color = Color(0xFFFFEBD2),
                                style = MaterialTheme.typography.bodySmall
                            )
                            for (labelResId in missingFirmwareLabelResIds) {
                                Text(
                                    "• ${stringResource(labelResId)}",
                                    color = Color(0xFFFFEBD2)
                                )
                            }
                            OutlinedButton(
                                onClick = onInstallFirmware,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("INSTALL MY FIRMWARE")
                            }
                        }
                    }
                }

                Text(
                    "Compatibility metadata is synced by Vita3K. This launcher does not include the commercial game PKG, update PKG, firmware, or license keys.",
                    color = Color(0xFF8D9AA2),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
