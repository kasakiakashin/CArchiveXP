package com.local.carchivexp

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.provider.DocumentsContract
import com.local.carchivexp.data.locations.LocationsRepository
import com.local.carchivexp.data.settings.SettingsRepository
import com.local.carchivexp.data.shizuku.ShizukuBridge
import com.local.carchivexp.ui.BrowserScreen
import com.local.carchivexp.ui.BrowserViewModel
import com.local.carchivexp.ui.SettingsScreen
import com.local.carchivexp.ui.theme.AppTheme
import java.io.File
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: BrowserViewModel by viewModels()

    private val legacyPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            viewModel.onResume()
        }

    private val pickFolderLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) viewModel.addSafLocation(uri, treeDisplayName(uri))
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        SettingsRepository.init(this)
        LocationsRepository.init(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ShizukuBridge.init(packageName)
        setContent {
            val settings by SettingsRepository.settings.collectAsStateWithLifecycle()
            var showSettings by rememberSaveable { mutableStateOf(false) }
            AppTheme(settings) {
                BackHandler(enabled = showSettings) { showSettings = false }
                AnimatedContent(
                    targetState = showSettings,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "screen",
                ) { settingsOpen ->
                    if (settingsOpen) {
                        SettingsScreen(onBack = { showSettings = false })
                    } else {
                        BrowserScreen(
                            viewModel = viewModel,
                            onRequestAllFilesAccess = ::requestAllFilesAccess,
                            onOpenFile = ::openFile,
                            onOpenUri = ::openUri,
                            onPickSafFolder = {
                                try {
                                    pickFolderLauncher.launch(null)
                                } catch (_: ActivityNotFoundException) {
                                    Toast.makeText(this@MainActivity, "Seletor de pastas indisponível", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onOpenSettings = { showSettings = true },
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        ShizukuBridge.refresh()
        viewModel.onResume()
    }

    private fun treeDisplayName(treeUri: Uri): String? = runCatching {
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
        contentResolver.query(docUri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()

    private fun openUri(uri: Uri, name: String) {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: contentResolver.getType(uri) ?: "*/*"
        try {
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(intent, "Abrir com"))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Nenhum app para abrir este arquivo", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openFile(path: String) {
        val file = File(path)
        val ext = file.extension.lowercase(Locale.ROOT)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
        try {
            val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(intent, "Abrir com"))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Nenhum app para abrir este arquivo", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, e.message ?: "Não foi possível abrir", Toast.LENGTH_SHORT).show()
        }
    }

    private fun requestAllFilesAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:$packageName")
            )
            try {
                startActivity(intent)
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        } else {
            legacyPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                )
            )
        }
    }
}
