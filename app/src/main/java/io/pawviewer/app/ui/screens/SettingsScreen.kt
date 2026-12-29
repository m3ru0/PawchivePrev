package io.pawviewer.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import io.pawviewer.app.BuildConfig
import io.pawviewer.app.data.prefs.PostDatePref
import io.pawviewer.app.data.prefs.ReaderMode
import io.pawviewer.app.data.prefs.ThemeMode
import io.pawviewer.app.data.prefs.UserSettings
import io.pawviewer.app.ui.theme.PawColors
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
        containerColor = PawColors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PawColors.background)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text("AJU", style = MaterialTheme.typography.headlineSmall, color = PawColors.textPrimary)
                Text("STES", style = MaterialTheme.typography.headlineSmall, color = PawColors.accentText)
            }

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item {
                    SectionCard("Apariencia") {
                        Text("Tema de la aplicación", style = MaterialTheme.typography.titleSmall, color = PawColors.textPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            ThemeMode.entries.forEach { mode ->
                                val selected = settings.themeMode == mode
                                Surface(
                                    color = if (selected) PawColors.pillActive else PawColors.elevated,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { viewModel.setThemeMode(mode) },
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp),
                                    ) {
                                        Text(
                                            mode.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) PawColors.onPillActive else PawColors.textPrimary,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    SectionCard("Dominio base (anticaídas)") {
                        Text(
                            "Si Pawchive cambia de dominio, cámbialo aquí. Tus favoritos guardados usan rutas relativas y no se pierden.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PawColors.textMuted,
                        )
                        OutlinedTextField(
                            value = baseUrlInput,
                            onValueChange = { baseUrlInput = it },
                            singleLine = true,
                            label = { Text("URL base") },
                            shape = RoundedCornerShape(50),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = PawColors.pillActive,
                                unfocusedBorderColor = PawColors.stroke,
                                focusedContainerColor = PawColors.background,
                                unfocusedContainerColor = PawColors.background,
                                focusedTextColor = PawColors.textPrimary,
                                unfocusedTextColor = PawColors.textPrimary,
                                focusedLabelColor = PawColors.textPrimary,
                                unfocusedLabelColor = PawColors.textMuted,
                                cursorColor = PawColors.accent,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            "Imágenes derivadas: ${settings.imgUrl}",
                            style = MaterialTheme.typography.bodySmall,
                            color = PawColors.accentText,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { viewModel.saveBaseUrl(baseUrlInput) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PawColors.pillActive,
                                    contentColor = PawColors.onPillActive,
                                ),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Guardar dominio", fontWeight = FontWeight.Bold)
                            }
                            TextButton(onClick = {
                                baseUrlInput = UserSettings.DEFAULT_BASE_URL
                                viewModel.saveBaseUrl(UserSettings.DEFAULT_BASE_URL)
                            }) {
                                Text("Defecto", color = PawColors.textMuted, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                item {
                    SectionCard("Cuenta y favoritos") {
                        Text(
                            "Estado: ${if (settings.accountLoggedIn) "Sesión activa" else "No conectado"}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (settings.accountLoggedIn) PawColors.success else PawColors.textMuted,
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
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PawColors.pillActive,
                                    contentColor = PawColors.onPillActive,
                                ),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Iniciar sesión", maxLines = 1)
                            }
                            Button(
                                onClick = viewModel::syncAccountNow,
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PawColors.accent,
                                    contentColor = PawColors.onAccent,
                                ),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Sincronizar ahora", maxLines = 1, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (settings.accountLoggedIn) {
                            TextButton(onClick = viewModel::logoutAccount) {
                                Text("Cerrar sesión (mantiene favoritos locales)", color = PawColors.textMuted)
                            }
                        }
                    }
                }

                item {
                    SectionCard("Respaldo local (JSON)") {
                        Text(
                            "Exporta o importa tus favoritos locales como copia extra de seguridad.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PawColors.textMuted,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { exportLauncher.launch("pawviewer_favoritos.json") },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PawColors.elevated,
                                    contentColor = PawColors.textPrimary,
                                ),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Exportar JSON", fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PawColors.elevated,
                                    contentColor = PawColors.textPrimary,
                                ),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Importar JSON", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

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
                        Text("Fecha preferida de posts", style = MaterialTheme.typography.titleSmall, color = PawColors.textPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            PostDatePref.entries.forEach { pref ->
                                val selected = settings.postDatePref == pref
                                Surface(
                                    color = if (selected) PawColors.pillActive else PawColors.elevated,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { viewModel.setPostDatePref(pref) },
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)) {
                                        Text(
                                            text = when (pref) {
                                                PostDatePref.PUBLISHED -> "Publicación"
                                                PostDatePref.ADDED -> "Añadido"
                                                PostDatePref.EDITED -> "Editado"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) PawColors.onPillActive else PawColors.textPrimary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    SectionCard("Lector y video") {
                        Text("Modo de galería por defecto", style = MaterialTheme.typography.titleSmall, color = PawColors.textPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            ReaderMode.entries.forEach { mode ->
                                val selected = settings.readerMode == mode
                                Surface(
                                    color = if (selected) PawColors.pillActive else PawColors.elevated,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { viewModel.setReaderMode(mode) },
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp)) {
                                        Text(
                                            mode.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) PawColors.onPillActive else PawColors.textPrimary,
                                        )
                                    }
                                }
                            }
                        }
                        ToggleRow(
                            title = "Reproducir videos automáticamente",
                            subtitle = "Inicia la reproducción automática en videos y enlaces directos (MediaFire, Drive, Pixeldrain, Catbox).",
                            checked = settings.autoPlayVideos,
                            onCheckedChange = viewModel::setAutoPlayVideos,
                        )
                        Button(
                            onClick = viewModel::clearCache,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PawColors.elevated,
                                contentColor = PawColors.textPrimary,
                            ),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Limpiar caché de red", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                item {
                    SectionCard("Aplicación") {
                        Text(
                            "Versión instalada: v${BuildConfig.VERSION_NAME} (compilación ${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = PawColors.textPrimary,
                        )
                        Text(
                            "Con el keystore fijo configurado en GitHub Actions, cada APK nuevo se instala encima conservando favoritos y ajustes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PawColors.textMuted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Surface(
        color = PawColors.card,
        shape = RoundedCornerShape(22.dp),
        border = if (PawColors.isDark) BorderStroke(1.dp, PawColors.stroke) else null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                title.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = PawColors.accentText,
                fontWeight = FontWeight.ExtraBold,
            )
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
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = PawColors.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = PawColors.textMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = PawColors.onAccent,
                checkedTrackColor = PawColors.accent,
                uncheckedThumbColor = PawColors.textMuted,
                uncheckedTrackColor = PawColors.elevated,
                uncheckedBorderColor = PawColors.stroke,
            ),
        )
    }
}
