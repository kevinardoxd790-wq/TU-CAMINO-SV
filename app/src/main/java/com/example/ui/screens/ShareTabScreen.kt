package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.BroadcastOnPersonal
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.OptimizationSettings
import com.example.model.BeaconStatus
import com.example.model.EcoDataMode
import com.example.ui.theme.MonoFontFamily
import com.example.util.ShareCodeCodec
import com.example.viewmodel.BroadcastUiState
import com.example.viewmodel.TelemetryStats

@Composable
fun ShareTabScreen(
  broadcast: BroadcastUiState,
  optimizationSettings: OptimizationSettings,
  telemetry: TelemetryStats,
  hasLocationPermission: Boolean,
  onRequestLocationPermission: () -> Unit,
  onUpdateAlias: (String) -> Unit,
  onStartSharing: () -> Unit,
  onTogglePause: () -> Unit,
  onStopSharing: () -> Unit,
  onSelectEcoMode: (EcoDataMode) -> Unit,
  onToggleOfflineMapOnly: (Boolean) -> Unit,
  onDismissError: () -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val clipboard = LocalClipboardManager.current
  var copiedFeedback by remember { mutableStateOf<String?>(null) }

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 14.dp),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Column(
      modifier = Modifier.widthIn(max = 580.dp).fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      if (broadcast.errorMessage != null) {
        Card(
          colors =
            CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
            )
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              text = broadcast.errorMessage,
              color = MaterialTheme.colorScheme.error,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.weight(1f)
            )
            OutlinedButton(onClick = onDismissError) {
              Text("Cerrar")
            }
          }
        }
      }

      if (copiedFeedback != null) {
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = copiedFeedback ?: "",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
          )
        }
      }

      // Eye-catching Hero Card for 1-Tap Location Sharing
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
      ) {
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .background(
                Brush.verticalGradient(
                  listOf(
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                    MaterialTheme.colorScheme.surface
                  )
                )
              )
        ) {
          Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
          ) {
            val activeCode = broadcast.activeCode
            if (activeCode == null) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
              ) {
                Image(
                  painter = painterResource(id = R.drawable.tu_camino_sv_logo_1796585623382),
                  contentDescription = "Logo de Tu Camino SV",
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.size(56.dp).clip(RoundedCornerShape(16.dp))
                )
                Column {
                  Text(
                    text = "Comparte tu camino en vivo",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                  )
                  Text(
                    text = "Sin registro ni claves: escribe tu nombre y comparte tu movimiento en vivo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
              }

              OutlinedTextField(
                value = if (broadcast.hostAlias == "Mi ubicación") "" else broadcast.hostAlias,
                onValueChange = { onUpdateAlias(it) },
                label = { Text("Tu nombre o apodo (opcional)") },
                placeholder = { Text("Ej. Mamá, Carlos, Mi auto") },
                leadingIcon = {
                  Icon(Icons.Rounded.Person, contentDescription = null)
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("host_alias_input")
              )

              if (!hasLocationPermission) {
                Button(
                  onClick = onRequestLocationPermission,
                  shape = RoundedCornerShape(16.dp),
                  modifier = Modifier.fillMaxWidth().height(56.dp).testTag("share_grant_gps_button")
                ) {
                  Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(20.dp))
                  Spacer(Modifier.width(8.dp))
                  Text(
                    text = stringResource(R.string.start_sharing_cta),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                  )
                }
              } else {
                Button(
                  onClick = onStartSharing,
                  enabled = !broadcast.isStarting,
                  shape = RoundedCornerShape(16.dp),
                  modifier = Modifier.fillMaxWidth().height(58.dp).testTag("start_sharing_button")
                ) {
                  if (broadcast.isStarting) {
                    CircularProgressIndicator(
                      modifier = Modifier.size(22.dp),
                      color = MaterialTheme.colorScheme.onPrimary,
                      strokeWidth = 2.5.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Generando enlace...")
                  } else {
                    Icon(
                      imageVector = Icons.Rounded.BroadcastOnPersonal,
                      contentDescription = null,
                      modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                      text = stringResource(R.string.start_sharing_cta),
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.Bold
                    )
                  }
                }
              }
            } else {
              val formattedCode = ShareCodeCodec.formatForDisplay(activeCode)
              val deepLink = ShareCodeCodec.buildExclusiveDeepLink(activeCode)
              val isPaused = broadcast.status == BeaconStatus.PAUSED
              val badgeColor =
                if (isPaused) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = "Compartiendo en vivo",
                  style = MaterialTheme.typography.titleLarge,
                  fontWeight = FontWeight.Bold
                )
                Surface(
                  color = badgeColor.copy(alpha = 0.16f),
                  shape = RoundedCornerShape(10.dp)
                ) {
                  Text(
                    text = broadcast.status.labelEs.uppercase(),
                    color = badgeColor,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                  )
                }
              }

              Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(
                  modifier = Modifier.padding(14.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Text(
                    text = "CÓDIGO Y ENLACE EN VIVO",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                  Text(
                    text = formattedCode,
                    style = MaterialTheme.typography.headlineSmall,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("active_share_code_text")
                  )
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.Link,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(16.dp)
                    )
                    Text(
                      text = deepLink,
                      style = MaterialTheme.typography.bodySmall,
                      fontFamily = MonoFontFamily,
                      color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                  }
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                Button(
                  onClick = { shareViaWhatsApp(context, formattedCode, deepLink) },
                  colors =
                    ButtonDefaults.buttonColors(
                      containerColor = Color(0xFF16A34A),
                      contentColor = Color.White
                    ),
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier.weight(1f).height(54.dp).testTag("share_whatsapp_button")
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Chat,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                  )
                  Spacer(Modifier.width(8.dp))
                  Text(
                    text = stringResource(R.string.share_whatsapp_cta),
                    fontWeight = FontWeight.Bold
                  )
                }

                OutlinedButton(
                  onClick = {
                    val payloadText = "$deepLink (Código: $formattedCode)"
                    clipboard.setText(AnnotatedString(payloadText))
                    copiedFeedback = "Ubicación copiada: $formattedCode"
                  },
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier.weight(1f).height(54.dp).testTag("copy_location_button")
                ) {
                  Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp)
                  )
                  Spacer(Modifier.width(8.dp))
                  Text(
                    text = stringResource(R.string.copy_location_cta),
                    fontWeight = FontWeight.SemiBold
                  )
                }
              }

              TextButton(
                onClick = { shareDeepLink(context, formattedCode, deepLink) },
                modifier = Modifier.align(Alignment.CenterHorizontally).testTag("share_other_apps_button")
              ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Enviar por otra app")
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                OutlinedButton(
                  onClick = onTogglePause,
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier.weight(1f).height(48.dp).testTag("toggle_pause_button")
                ) {
                  Icon(
                    imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                  )
                  Spacer(Modifier.width(6.dp))
                  Text(if (isPaused) "Reanudar" else "Pausar")
                }

                Button(
                  onClick = onStopSharing,
                  colors =
                    ButtonDefaults.buttonColors(
                      containerColor = MaterialTheme.colorScheme.error,
                      contentColor = MaterialTheme.colorScheme.onError
                    ),
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier.weight(1f).height(48.dp).testTag("stop_sharing_button")
                ) {
                  Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Finalizar")
                }
              }
            }
          }
        }
      }

      // Compact Data Saver Controls
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Icon(
              imageVector = Icons.Rounded.DataSaverOn,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary
            )
            Column {
              Text(
                text = "Ahorro de datos",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
              )
              Text(
                text =
                  "${optimizationSettings.ecoMode.descriptionEs} (${optimizationSettings.ecoMode.estConsumptionEs})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            EcoDataMode.entries.forEach { mode ->
              val selected = optimizationSettings.ecoMode == mode
              FilterChip(
                selected = selected,
                onClick = { onSelectEcoMode(mode) },
                label = {
                  Text(
                    text = mode.labelEs,
                    maxLines = 1
                  )
                },
                modifier = Modifier.weight(1f).testTag("eco_mode_${mode.name}")
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Mapa solo en caché (0 B)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
              )
              Text(
                text = "Usa mapas ya guardados y solo gasta en rutas.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
            Spacer(Modifier.width(12.dp))
            Switch(
              checked = optimizationSettings.offlineMapCacheOnly,
              onCheckedChange = onToggleOfflineMapOnly,
              modifier = Modifier.testTag("offline_map_only_switch")
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            DataStatItem("Enviados", ShareCodeCodec.formatBytes(telemetry.bytesSent))
            DataStatItem("Recibidos", ShareCodeCodec.formatBytes(telemetry.bytesReceived))
            DataStatItem("Ahorrados", "${telemetry.skippedStationaryUpdates} quieto")
          }
        }
      }
    }
  }
}

@Composable
private fun DataStatItem(label: String, value: String) {
  Column {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text(
      text = value,
      style = MaterialTheme.typography.titleMedium,
      fontFamily = MonoFontFamily,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.primary
    )
  }
}

private fun buildShareMessage(formattedCode: String, deepLink: String): String {
  return "Mira mi ubicación en tiempo real en Tu Camino SV:\n$deepLink\n\nCódigo: $formattedCode"
}

private fun shareViaWhatsApp(
  context: Context,
  formattedCode: String,
  deepLink: String
) {
  val message = buildShareMessage(formattedCode, deepLink)
  val whatsappIntent =
    Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      setPackage("com.whatsapp")
      putExtra(Intent.EXTRA_TEXT, message)
    }
  try {
    context.startActivity(whatsappIntent)
  } catch (_: ActivityNotFoundException) {
    shareDeepLink(context, formattedCode, deepLink)
  }
}

private fun shareDeepLink(
  context: Context,
  formattedCode: String,
  deepLink: String
) {
  val intent =
    Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_SUBJECT, "Ubicación en vivo en Tu Camino SV")
      putExtra(Intent.EXTRA_TEXT, buildShareMessage(formattedCode, deepLink))
    }
  context.startActivity(Intent.createChooser(intent, "Compartir ubicación"))
}
