package io.pawviewer.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.pawviewer.app.data.prefs.PostDatePref
import io.pawviewer.app.data.prefs.ReaderMode
import io.pawviewer.app.data.prefs.UserSettings
import io.pawviewer.app.ui.theme.BorderInk
import io.pawviewer.app.ui.theme.CharcoalBg
import io.pawviewer.app.ui.theme.CharcoalElevated
import io.pawviewer.app.ui.theme.CharcoalSurface
import io.pawviewer.app.ui.theme.ForestGreenLight
import io.pawviewer.app.ui.theme.Terracotta
import io.pawviewer.app.ui.theme.TextPrimary
import io.pawviewer.app.ui.theme.TextSecondary
import io.pawviewer.app.ui.theme.WarmSand
import io.pawviewer.app.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onOpenLogin: () -> Unit,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var baseUrlInput by remember(settings.normalizedBaseUrl) { mutableStateOf(settings.normalizedBaseUrl) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = viewModel.exportBackupJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                snackbarHostState.showSnackbar("Respaldo de favoritos exportado")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                if (!content.isNullOrBlank()) {
                    viewModel.importBackupJson(content)
                }
            }
        }
    }

    Scaffold(
        containerColor = CharcoalBg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CharcoalSurface)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            ) {
                Text("AJUSTES", style = MaterialTheme.typography.headlineSmall, color = WarmSand)
            }
            HorizontalDivider(thickness = 1.5.dp, color = BorderInk)

            LazyColumn(
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                // Domain settings
                item {
                    SectionCard("Dominio base (anticaídas)") {
                        Text(
                            "Si Pawchive cambia de dominio, cámbialo aquí. Tus favoritos guardados usan rutas relativas y no se pierden.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                        OutlinedTextField(
                            value = baseUrlInput,
                            onValueChange = { baseUrlInput = it },
                            singleLine = true,
                            label = { Text("URL base") },
                            shape = RoundedCornerShape(8.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = WarmSand,
                                unfocusedBorderColor = BorderInk,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            "Imágenes derivadas: ${settings.imgUrl}",
                            style = MaterialTheme.typography.bodySmall,
                            color = WarmSand,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { viewModel.saveBaseUrl(baseUrlInput) },
                                colors = ButtonDefaults.buttonColors(containerColor = ForestGreenLight, contentColor = WarmSand),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Guardar dominio")
                            }
                            TextButton(onClick = {
                                baseUrlInput = UserSettings.DEFAULT_BASE_URL
                                viewModel.saveBaseUrl(UserSettings.DEFAULT_BASE_URL)
                            }) {
                                Text("Defecto", color = TextSecondary)
                            }
                        }
                    }
                }

                // Account & Sync
                item {
                    SectionCard("Cuenta y favoritos") {
                        Text(
                            "Estado: ${if (settings.accountLoggedIn) "Sesión activa" else "No conectado"}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (settings.accountLoggedIn) WarmSand else TextSecondary,
                        )
                        ToggleRow(
                            title = "Sincronizar cambios con la cuenta",
                            subtitle = "Al pulsar Favorito también intenta guardarlo/quitarlo en tu cuenta remota.",
                            checked = settings.syncMutationsToAccount,
                            onCheckedChange = viewModel::setSyncMutations,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onOpenLogin,
                                colors = ButtonDefaults.buttonColors(containerColor = ForestGreenLight, contentColor = WarmSand),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Iniciar sesión")
                            }
                            Button(
                                onClick = viewModel::syncAccountNow,
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = Terracotta, contentColor = WarmSand),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Sincronizar ahora")
                            }
                        }
                        if (settings.accountLoggedIn) {
                            TextButton(onClick = viewModel::logoutAccount) {
                                Text("Cerrar sesión (mantiene favoritos locales)", color = TextSecondary)
                            }
                        }
                    }
                }

                // Local backup
                item {
                    SectionCard("Respaldo local (JSON)") {
                        Text(
                            "Exporta o importa tus favoritos locales como copia extra de seguridad.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { exportLauncher.launch("pawviewer_favoritos.json") },
                                colors = ButtonDefaults.buttonColors(containerColor = CharcoalElevated, contentColor = WarmSand),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Exportar JSON")
                            }
                            Button(
                                onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                                colors = ButtonDefaults.buttonColors(containerColor = CharcoalElevated, contentColor = WarmSand),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Importar JSON")
                            }
                        }
                    }
                }

                // Media & Reading
                item {
                    SectionCard("Imágenes y fuente") {
                        ToggleRow(
                            title = "Usar imágenes de baja resolución",
                            subtitle = "Carga miniaturas más rápido y ahorra datos.",
                            checked = settings.useLowResImg,
                            onCheckedChange = viewModel::setUseLowResImg,
                        )
                        ToggleRow(
                            title = "Fallback automático a miniatura",
                            subtitle = "Si falla una imagen completa o un servidor nX, usa la miniatura.",
                            checked = settings.fallbackLowResImg,
                            onCheckedChange = viewModel::setFallbackLowResImg,
                        )
                        ToggleRow(
                            title = "Leer imágenes dentro de .zip",
                            subtitle = "Usa rangos HTTP sin bajar todo el archivo. Omite 7z, rar y zips con clave.",
                            checked = settings.includeZipImages,
                            onCheckedChange = viewModel::setIncludeZipImages,
                        )
                        ToggleRow(
                            title = "Mostrar Fancards de Fanbox",
                            subtitle = "Agrega el botón Fancards en perfiles de Pixiv Fanbox.",
                            checked = settings.showFancards,
                            onCheckedChange = viewModel::setShowFancards,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text("Fecha preferida de posts", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            PostDatePref.entries.forEach { pref ->
                                val selected = settings.postDatePref == pref
                                Surface(
                                    color = if (selected) ForestGreenLight else CharcoalElevated,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, BorderInk),
                                    modifier = Modifier.weight(1f).clickable { viewModel.setPostDatePref(pref) },
                                ) {
                                    Text(
                                        text = when (pref) {
                                            PostDatePref.PUBLISHED -> "Publicación"
                                            PostDatePref.ADDED -> "Añadido"
                                            PostDatePref.EDITED -> "Editado"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) WarmSand else TextSecondary,
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Reader & Video
                item {
                    SectionCard("Lector y video") {
                        Text("Modo de galería por defecto", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            ReaderMode.entries.forEach { mode ->
                                val selected = settings.readerMode == mode
                                Surface(
                                    color = if (selected) ForestGreenLight else CharcoalElevated,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, BorderInk),
                                    modifier = Modifier.weight(1f).clickable { viewModel.setReaderMode(mode) },
                                ) {
                                    Text(
                                        mode.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) WarmSand else TextSecondary,
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
                                    )
                                }
                            }
                        }
                        ToggleRow(
                            title = "Reproducir videos automáticamente",
                            subtitle = "Inicia la reproducción al abrir un video o enlace directo de MediaFire.",
                            checked = settings.autoPlayVideos,
                            onCheckedChange = viewModel::setAutoPlayVideos,
                        )
                        Button(
                            onClick = viewModel::clearCache,
                            colors = ButtonDefaults.buttonColors(containerColor = CharcoalElevated, contentColor = TextPrimary),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Limpiar caché de red")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Surface(
        color = CharcoalSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.5.dp, BorderInk),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = WarmSand, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = WarmSand,
                checkedTrackColor = ForestGreenLight,
            ),
        )
    }
}
