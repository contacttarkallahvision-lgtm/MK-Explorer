package com.mkexplorer

import android.net.Uri
import android.content.Intent
import android.webkit.MimeTypeMap
import android.provider.Settings
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipOutputStream
import java.util.zip.ZipInputStream
import java.util.zip.ZipEntry

private data class InstalledApp(val label: String, val packageName: String)
private data class RecentFile(val name: String, val uri: Uri, val openedAt: Long)
private data class StorageFinding(val name: String, val reason: String, val uri: Uri)
private data class StorageScanResult(
    val fileCount: Int,
    val folderCount: Int,
    val totalBytes: Long,
    val hiddenCount: Int,
    val findings: List<StorageFinding>,
    val truncated: Boolean
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MKExplorerApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MKExplorerApp() {
    val context = LocalContext.current
    val folderPrefs = remember { context.getSharedPreferences("mk_file_access", android.content.Context.MODE_PRIVATE) }
    var rootUri by remember { mutableStateOf(folderPrefs.getString("root_uri", null)?.let(Uri::parse)) }
    var currentDirectory by remember { mutableStateOf(rootUri?.let { DocumentFile.fromTreeUri(context, it) }) }
    var folderLabel by remember { mutableStateOf(currentDirectory?.name ?: "Aucun dossier sélectionné") }
    var status by remember { mutableStateOf("Choisissez un dossier pour commencer.") }
    var searchText by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf("Nom") }
    val backStack = remember { mutableStateListOf<DocumentFile>() }
    var refreshKey by remember { mutableStateOf(0) }
    var fileToRename by remember { mutableStateOf<DocumentFile?>(null) }
    var renameText by remember { mutableStateOf("") }
    var fileToTransfer by remember { mutableStateOf<DocumentFile?>(null) }
    val pendingTransfers = remember { mutableStateListOf<DocumentFile>() }
    var transferMode by remember { mutableStateOf("Copier") }
    var showMoveConfirmation by remember { mutableStateOf(false) }
    var fileToDelete by remember { mutableStateOf<DocumentFile?>(null) }
    var showApps by remember { mutableStateOf(false) }
    var showRecents by remember { mutableStateOf(false) }
    var showClearRecentConfirmation by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var createFolderMode by remember { mutableStateOf(true) }
    var newItemName by remember { mutableStateOf("") }
    var showFavoritesOnly by remember { mutableStateOf(false) }
    var categoryFilter by remember { mutableStateOf("Tout") }
    var showHiddenFiles by remember { mutableStateOf(false) }
    var gridMode by remember { mutableStateOf(false) }
    var detailsFile by remember { mutableStateOf<DocumentFile?>(null) }
    val selectedItems = remember { mutableStateListOf<DocumentFile>() }
    var selectionMode by remember { mutableStateOf(false) }
    var showBulkDeleteConfirmation by remember { mutableStateOf(false) }
    var showBulkMoveConfirmation by remember { mutableStateOf(false) }
    val recentPrefs = remember { context.getSharedPreferences("mk_recent_files", android.content.Context.MODE_PRIVATE) }
    var recentRefresh by remember { mutableStateOf(0) }
    val recentFiles = remember(recentRefresh) {
        recentPrefs.getStringSet("entries", emptySet())?.mapNotNull { raw ->
            val parts = raw.split("|", limit = 3)
            val timestamp = parts.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            val uriText = parts.getOrNull(1) ?: return@mapNotNull null
            val name = parts.getOrNull(2) ?: "Sans nom"
            RecentFile(name, Uri.parse(uriText), timestamp)
        }?.sortedByDescending { it.openedAt } ?: emptyList()
    }
    val recordRecent: (DocumentFile) -> Unit = { file ->
        val uriText = file.uri.toString()
        val previous = recentPrefs.getStringSet("entries", emptySet()) ?: emptySet()
        val retained = previous.filterNot { it.split("|", limit = 3).getOrNull(1) == uriText }
        val entry = "${System.currentTimeMillis()}|${uriText}|${file.name ?: "Sans nom"}"
        val updated = (retained + entry).sortedByDescending { it.substringBefore("|").toLongOrNull() ?: 0L }.take(20).toSet()
        recentPrefs.edit().putStringSet("entries", updated).apply()
        recentRefresh++
    }
    val favoritesPrefs = remember { context.getSharedPreferences("mk_favorites", android.content.Context.MODE_PRIVATE) }
    val favorites = remember(refreshKey) { favoritesPrefs.getStringSet("uris", emptySet())?.toSet() ?: emptySet() }
    var showSecurity by remember { mutableStateOf(false) }
    var showDashboard by remember { mutableStateOf(false) }
    var showStorageScan by remember { mutableStateOf(false) }
    var isStorageScanning by remember { mutableStateOf(false) }
    var storageScanResult by remember { mutableStateOf<StorageScanResult?>(null) }
    var fileToCheckOnline by remember { mutableStateOf<StorageFinding?>(null) }
    var showClearHistoryConfirmation by remember { mutableStateOf(false) }
    var historyRefresh by remember { mutableStateOf(0) }
    val coroutineScope = rememberCoroutineScope()
    val historyPrefs = remember { context.getSharedPreferences("mk_security_history", android.content.Context.MODE_PRIVATE) }
    val scanHistory = remember(showDashboard, showSecurity, historyRefresh) {
        historyPrefs.getStringSet("entries", emptySet())?.toList()?.sortedDescending() ?: emptyList()
    }
    val installedApps = remember(showApps, showSecurity) {
        if (!showApps && !showSecurity) emptyList() else {
            val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            context.packageManager.queryIntentActivities(launcherIntent, 0)
                .mapNotNull { info ->
                    val packageName = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (packageName == context.packageName) null else InstalledApp(
                        info.loadLabel(context.packageManager).toString(), packageName
                    )
                }
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase() }
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
                rootUri = uri
                folderPrefs.edit().putString("root_uri", uri.toString()).apply()
                val root = DocumentFile.fromTreeUri(context, uri)
                currentDirectory = root
                backStack.clear()
                searchText = ""
                folderLabel = root?.name ?: "Dossier sélectionné"
                status = "Dossier prêt."
                refreshKey++
            } catch (e: Exception) {
                status = "Accès refusé. Choisissez à nouveau le dossier."
            }
        }
    }

    val destinationPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        val source = fileToTransfer
        val sources = if (source != null) listOf(source) else pendingTransfers.toList()
        if (uri != null && sources.isNotEmpty()) {
            try {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
                val destination = DocumentFile.fromTreeUri(context, uri)
                if (destination == null || !destination.isDirectory) {
                    status = "Dossier de destination inaccessible."
                } else if (source != null && (destination.uri == source.uri || isInsideSource(source, destination))) {
                    status = "Destination invalide : choisissez un autre dossier."
                } else if (source != null) {
                    if (destination.findFile(source.name ?: "") != null) {
                        status = "Un élément portant ce nom existe déjà dans la destination."
                    } else {
                        val copied = copyDocumentFile(source, destination, context)
                        if (!copied) {
                            try { destination.findFile(source.name ?: "")?.delete() } catch (_: Exception) { }
                            status = "Copie incomplète ou impossible. L'original est conservé."
                        } else if (transferMode == "Déplacer") {
                            val deleted = try { source.delete() } catch (_: Exception) { false }
                            status = if (deleted) "Déplacement terminé."
                                else "Copie réussie, mais l'original est conservé : suppression impossible."
                        } else {
                            status = "Copie terminée."
                        }
                    }
                } else {
                    var copiedCount = 0
                    var movedCount = 0
                    var copyOnlyCount = 0
                    var skippedCount = 0
                    sources.forEach { item ->
                        val name = item.name ?: ""
                        val invalidDestination = destination.uri == item.uri || isInsideSource(item, destination)
                        if (name.isBlank() || invalidDestination || destination.findFile(name) != null) {
                            skippedCount++
                        } else if (copyDocumentFile(item, destination, context)) {
                            if (transferMode == "Déplacer") {
                                if (try { item.delete() } catch (_: Exception) { false }) movedCount++
                                else copyOnlyCount++
                            } else {
                                copiedCount++
                            }
                        } else {
                            try { destination.findFile(name)?.delete() } catch (_: Exception) { }
                            skippedCount++
                        }
                    }
                    status = if (transferMode == "Déplacer")
                        "$movedCount élément(s) déplacé(s), $copyOnlyCount copié(s) sans suppression de l'original, $skippedCount ignoré(s)."
                    else "$copiedCount élément(s) copié(s), $skippedCount ignoré(s). Les originaux sont conservés."
                    pendingTransfers.clear()
                    selectedItems.clear()
                    selectionMode = false
                }
                refreshKey++
            } catch (_: Exception) {
                status = "Opération impossible. Vérifiez les autorisations."
            }
        } else {
            status = "Opération annulée."
        }
        fileToTransfer = null
        pendingTransfers.clear()
    }

    val visibleFiles = remember(currentDirectory, refreshKey, searchText, sortMode, showFavoritesOnly, favorites, categoryFilter, showHiddenFiles) {
        val files = currentDirectory?.listFiles()?.toList() ?: emptyList()
        val matching = files.filter {
            (it.name ?: "").contains(searchText.trim(), ignoreCase = true) &&
                (!showFavoritesOnly || it.uri.toString() in favorites) &&
                (showHiddenFiles || !(it.name ?: "").startsWith(".")) &&
                matchesFileCategory(it, categoryFilter)
        }
        val sorted = when (sortMode) {
            "Taille" -> matching.sortedByDescending { if (it.isDirectory) -1L else it.length() }
            "Date" -> matching.sortedByDescending { it.lastModified() }
            else -> matching.sortedBy { it.name ?: "" }
        }
        sorted.sortedByDescending { it.isDirectory }
    }

    val appColors = if (isSystemInDarkTheme()) {
        darkColorScheme(
            primary = Color(0xFF90CAF9),
            secondary = Color(0xFF80CBC4),
            tertiary = Color(0xFFFFCC80),
            background = Color(0xFF101820),
            surface = Color(0xFF18232D)
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF1565C0),
            secondary = Color(0xFF00897B),
            tertiary = Color(0xFFEF6C00),
            background = Color(0xFFF3F6FA),
            surface = Color(0xFFFFFFFF)
        )
    }
    MaterialTheme(colorScheme = appColors) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = MaterialTheme.shapes.extraLarge
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("MK EXPLORER", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text("Vos fichiers. Votre espace.", style = MaterialTheme.typography.headlineSmall)
                        Text("Organisez, retrouvez et partagez vos fichiers en un seul endroit.", style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { folderPicker.launch(null) }) { Text("Importer un dossier") }
                            OutlinedButton(onClick = { showCreateDialog = true; createFolderMode = true; newItemName = "" }, enabled = currentDirectory != null) { Text("Nouveau +") }
                        }
                    }
                }
                TopAppBar(
                    title = { Text("MK Explorer 2.3") },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = { showApps = false; showRecents = false; showSecurity = false; showDashboard = false; showStorageScan = false }) { Text("Fichiers") }
                    Button(onClick = { showApps = false; showRecents = true; showSecurity = false; showDashboard = false; showStorageScan = false }) { Text("Récents") }
                    Button(onClick = { showApps = true; showRecents = false; showSecurity = false; showDashboard = false; showStorageScan = false }) { Text("Applications") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = {
                        showApps = false
                        showRecents = false
                        showDashboard = false
                        showStorageScan = false
                        val summary = securityScanSummary(context)
                        val entry = "${System.currentTimeMillis()}|${summary.first}|${summary.second}"
                        val updated = (historyPrefs.getStringSet("entries", emptySet()) ?: emptySet()).toMutableSet()
                        updated.add(entry)
                        historyPrefs.edit().putStringSet("entries", updated).apply()
                        historyRefresh++
                        showSecurity = true
                    }) { Text("Sécurité") }
                    Button(onClick = { showApps = false; showRecents = false; showSecurity = false; showDashboard = true; showStorageScan = false }) { Text("Tableau de bord") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = { showApps = false; showRecents = false; showSecurity = false; showDashboard = false; showStorageScan = true }) { Text("Analyser le stockage") }
                }
                if (!showApps && !showRecents && !showSecurity && !showDashboard && !showStorageScan) {
                Text("Explorateur de fichiers", style = MaterialTheme.typography.headlineSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { folderPicker.launch(null) }) {
                        Text("Choisir un dossier")
                    }
                    if (backStack.isNotEmpty()) {
                        Button(onClick = {
                            currentDirectory = backStack.removeAt(backStack.lastIndex)
                            folderLabel = currentDirectory?.name ?: "Dossier sélectionné"
                            selectedItems.clear()
                            selectionMode = false
                            searchText = ""
                            status = "Dossier précédent."
                            refreshKey++
                        }) {
                            Text("Retour")
                        }
                    }
                }
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("EMPLACEMENT ACTUEL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(folderLabel, style = MaterialTheme.typography.titleMedium)
                        Text(currentDirectory?.uri?.lastPathSegment ?: "Aucun emplacement ouvert", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { gridMode = !gridMode }) { Text(if (gridMode) "Vue liste" else "Vue grille") }
                    OutlinedButton(onClick = { showFavoritesOnly = !showFavoritesOnly }) { Text(if (showFavoritesOnly) "Tous les fichiers" else "★ Favoris") }
                    OutlinedButton(onClick = { showCreateDialog = true; createFolderMode = true; newItemName = "" }, enabled = currentDirectory != null) { Text("Créer") }
                }
                Text(folderLabel, style = MaterialTheme.typography.titleMedium)
                Text(
                    currentDirectory?.name ?: "Aucun emplacement ouvert",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(status, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    listOf("Tout", "Images", "Vidéos", "Audio").forEach { category ->
                        OutlinedButton(onClick = { categoryFilter = category }) { Text(if (categoryFilter == category) "• $category" else category) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    listOf("Documents", "Archives", "APK").forEach { category ->
                        OutlinedButton(onClick = { categoryFilter = category }) { Text(if (categoryFilter == category) "• $category" else category) }
                    }
                    OutlinedButton(onClick = { showHiddenFiles = !showHiddenFiles; refreshKey++ }) { Text(if (showHiddenFiles) "Masqués : oui" else "Masqués : non") }
                }
                OutlinedTextField(
                    value = searchText,
                    onValueChange = { searchText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Rechercher un fichier ou dossier") },
                    singleLine = true
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Trier par : $sortMode", modifier = Modifier.weight(1f))
                    Button(onClick = {
                        sortMode = when (sortMode) {
                            "Nom" -> "Taille"
                            "Taille" -> "Date"
                            else -> "Nom"
                        }
                    }) {
                        Text("Changer")
                    }
                }
                if (selectionMode || selectedItems.isNotEmpty()) {
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${selectedItems.size} élément(s) sélectionné(s)", style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { visibleFiles.forEach { if (it !in selectedItems) selectedItems.add(it) } }) { Text("Tout sélectionner") }
                                TextButton(onClick = { selectedItems.clear(); selectionMode = false }) { Text("Terminer") }
                                TextButton(onClick = { selectedItems.clear() }) { Text("Effacer la sélection") }
                                TextButton(onClick = { showBulkDeleteConfirmation = true }, enabled = selectedItems.isNotEmpty()) { Text("Supprimer") }
                                TextButton(onClick = { pendingTransfers.clear(); pendingTransfers.addAll(selectedItems); transferMode = "Copier"; destinationPicker.launch(null) }, enabled = selectedItems.isNotEmpty()) { Text("Copier vers…") }
                                TextButton(onClick = { pendingTransfers.clear(); pendingTransfers.addAll(selectedItems); transferMode = "Déplacer"; showBulkMoveConfirmation = true }, enabled = selectedItems.isNotEmpty()) { Text("Déplacer vers…") }
                            }
                        }
                    }
                } else {
                    TextButton(onClick = { selectionMode = true; selectedItems.clear() }) { Text("Activer la sélection multiple") }
                }
                if (showBulkMoveConfirmation) {
                    AlertDialog(
                        onDismissRequest = { showBulkMoveConfirmation = false; pendingTransfers.clear() },
                        title = { Text("Confirmer le déplacement groupé") },
                        text = { Text("Les ${pendingTransfers.size} élément(s) seront copiés vers le dossier choisi. Chaque original ne sera supprimé qu'après vérification de sa copie. Continuer ?") },
                        confirmButton = {
                            TextButton(onClick = {
                                showBulkMoveConfirmation = false
                                destinationPicker.launch(null)
                            }) { Text("Choisir la destination") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showBulkMoveConfirmation = false; pendingTransfers.clear() }) { Text("Annuler") }
                        }
                    )
                }
                if (showBulkDeleteConfirmation) {
                    AlertDialog(
                        onDismissRequest = { showBulkDeleteConfirmation = false },
                        title = { Text("Supprimer plusieurs éléments ?") },
                        text = { Text("Confirmer la suppression de ${selectedItems.size} élément(s) ? Cette action est irréversible.") },
                        confirmButton = {
                            TextButton(onClick = {
                                var deleted = 0
                                selectedItems.toList().forEach { item -> if (try { item.delete() } catch (_: Exception) { false }) deleted++ }
                                selectedItems.clear()
                                status = "${deleted} élément(s) supprimé(s)."
                                showBulkDeleteConfirmation = false
                                refreshKey++
                            }) { Text("Confirmer la suppression") }
                        },
                        dismissButton = { TextButton(onClick = { showBulkDeleteConfirmation = false }) { Text("Annuler") } }
                    )
                }
                Divider()
                }
                if (showClearRecentConfirmation) {
                    AlertDialog(
                        onDismissRequest = { showClearRecentConfirmation = false },
                        title = { Text("Effacer les fichiers récents ?") },
                        text = { Text("La liste locale des fichiers récemment ouverts sera effacée. Les fichiers eux-mêmes ne seront pas supprimés.") },
                        confirmButton = {
                            TextButton(onClick = {
                                recentPrefs.edit().remove("entries").apply()
                                recentRefresh++
                                showClearRecentConfirmation = false
                            }) { Text("Effacer la liste") }
                        },
                        dismissButton = { TextButton(onClick = { showClearRecentConfirmation = false }) { Text("Annuler") } }
                    )
                }
                if (showClearHistoryConfirmation) {
                    AlertDialog(
                        onDismissRequest = { showClearHistoryConfirmation = false },
                        title = { Text("Effacer l’historique ?") },
                        text = { Text("Toutes les entrées locales de l’historique des analyses seront supprimées. Cette action est irréversible.") },
                        confirmButton = {
                            TextButton(onClick = {
                                historyPrefs.edit().remove("entries").apply()
                                historyRefresh++
                                showClearHistoryConfirmation = false
                            }) { Text("Effacer") }
                        },
                        dismissButton = { TextButton(onClick = { showClearHistoryConfirmation = false }) { Text("Annuler") } }
                    )
                }
                if (showCreateDialog) {
                    AlertDialog(
                        onDismissRequest = { showCreateDialog = false },
                        title = { Text(if (createFolderMode) "Créer un dossier" else "Créer un fichier") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = { createFolderMode = true }) { Text("Dossier") }
                                    TextButton(onClick = { createFolderMode = false }) { Text("Fichier") }
                                }
                                OutlinedTextField(value = newItemName, onValueChange = { newItemName = it }, label = { Text("Nom") }, singleLine = true)
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                val parent = currentDirectory
                                val name = newItemName.trim()
                                if (parent == null || name.isBlank() || name.contains("/") || name.contains("\\")) {
                                    status = "Nom ou emplacement invalide."
                                } else {
                                    val created = try {
                                        if (createFolderMode) parent.createDirectory(name)
                                        else parent.createFile("application/octet-stream", name)
                                    } catch (_: Exception) { null }
                                    status = if (created != null) "Élément créé." else "Création impossible ou nom déjà utilisé."
                                    refreshKey++
                                }
                                showCreateDialog = false
                            }) { Text("Créer") }
                        },
                        dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Annuler") } }
                    )
                }
                if (detailsFile != null) {
                    val f = detailsFile
                    AlertDialog(
                        onDismissRequest = { detailsFile = null },
                        title = { Text("Propriétés") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(f?.name ?: "Sans nom", style = MaterialTheme.typography.titleMedium)
                                Text(if (f?.isDirectory == true) "Type : Dossier" else "Type : Fichier")
                                Text("Taille : " + formatSize(f?.length() ?: 0L))
                                Text("Modifié : " + SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(f?.lastModified() ?: 0L)))
                                Text("Emplacement : " + (f?.parentFile?.name ?: "Inconnu"))
                            }
                        },
                        confirmButton = { TextButton(onClick = { detailsFile = null }) { Text("Fermer") } }
                    )
                }
                if (fileToRename != null) {
                    AlertDialog(
                        onDismissRequest = { fileToRename = null },
                        title = { Text("Renommer") },
                        text = {
                            OutlinedTextField(
                                value = renameText,
                                onValueChange = { renameText = it },
                                label = { Text("Nouveau nom") },
                                singleLine = true
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                val target = fileToRename
                                val newName = renameText.trim()
                                if (target != null && newName.isNotBlank() &&
                                    !newName.contains("/") && !newName.contains("\\")
                                ) {
                                    val success = try { target.renameTo(newName) } catch (e: Exception) { false }
                                    status = if (success) "Élément renommé." else "Renommage impossible. Vérifiez les autorisations et le nom."
                                    refreshKey++
                                } else {
                                    status = "Nom invalide."
                                }
                                fileToRename = null
                            }) { Text("Renommer") }
                        },
                        dismissButton = {
                            TextButton(onClick = { fileToRename = null }) { Text("Annuler") }
                        }
                    )
                }
                if (showMoveConfirmation) {
                    AlertDialog(
                        onDismissRequest = { showMoveConfirmation = false; fileToTransfer = null },
                        title = { Text("Confirmer le déplacement") },
                        text = { Text("L'élément sera d'abord copié. L'original ne sera supprimé que si la copie est réussie. Confirmer ?") },
                        confirmButton = {
                            TextButton(onClick = {
                                showMoveConfirmation = false
                                transferMode = "Déplacer"
                                destinationPicker.launch(null)
                            }) { Text("Continuer") }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                showMoveConfirmation = false
                                fileToTransfer = null
                            }) { Text("Annuler") }
                        }
                    )
                }
                if (fileToDelete != null) {
                    val target = fileToDelete
                    AlertDialog(
                        onDismissRequest = { fileToDelete = null },
                        title = { Text("Confirmer la suppression") },
                        text = {
                            Text(
                                "Voulez-vous vraiment supprimer « ${target?.name ?: "élément sans nom"} » ? " +
                                    if (target?.isDirectory == true)
                                        "Le dossier et son contenu peuvent être supprimés. Cette action est irréversible."
                                    else
                                        "Cette action est irréversible."
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                val success = try { target?.delete() == true } catch (e: Exception) { false }
                                status = if (success) "Élément supprimé."
                                    else "Suppression impossible. Vérifiez les autorisations ou si le dossier n'est pas vide."
                                fileToDelete = null
                                refreshKey++
                            }) { Text("Supprimer") }
                        },
                        dismissButton = {
                            TextButton(onClick = { fileToDelete = null }) { Text("Annuler") }
                        }
                    )
                }
                if (showRecents) {
                    Text("Fichiers récents", style = MaterialTheme.typography.titleLarge)
                    Text("Les 20 derniers fichiers ouverts sur cet appareil.", style = MaterialTheme.typography.bodySmall)
                    if (recentFiles.isEmpty()) {
                        Text("Aucun fichier récent. Ouvrez un fichier depuis l’explorateur pour le retrouver ici.")
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                            items(recentFiles) { recent ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(recent.name, style = MaterialTheme.typography.bodyLarge)
                                        Text(SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(recent.openedAt)), style = MaterialTheme.typography.bodySmall)
                                    }
                                    TextButton(onClick = {
                                        try {
                                            val mime = context.contentResolver.getType(recent.uri) ?: "*/*"
                                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                                setDataAndType(recent.uri, mime)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(intent, "Ouvrir le fichier avec"))
                                        } catch (_: Exception) {
                                            status = "Fichier récent inaccessible ou aucune application compatible."
                                        }
                                    }) { Text("Ouvrir") }
                                }
                                Divider()
                            }
                        }
                    }
                    TextButton(onClick = { showClearRecentConfirmation = true }, enabled = recentFiles.isNotEmpty()) { Text("Effacer les récents") }
                } else if (showDashboard) {
                    Text("Tableau de bord de sécurité", style = MaterialTheme.typography.titleMedium)
                    Text("Historique local des analyses", style = MaterialTheme.typography.bodyMedium)
                    Text("Les données restent sur cet appareil et ne sont pas envoyées sur Internet.", style = MaterialTheme.typography.bodySmall)
                    if (scanHistory.isEmpty()) {
                        Text("Aucune analyse enregistrée. Ouvrez Sécurité pour lancer et enregistrer une analyse.")
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(scanHistory) { entry ->
                                val parts = entry.split("|")
                                val timestamp = parts.getOrNull(0)?.toLongOrNull() ?: 0L
                                val appCount = parts.getOrNull(1) ?: "0"
                                val alertCount = parts.getOrNull(2) ?: "0"
                                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                    Text(
                                        SimpleDateFormat("dd/MM/yyyy à HH:mm", Locale.getDefault()).format(Date(timestamp)),
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    Text("$appCount application(s) examinée(s)", style = MaterialTheme.typography.bodySmall)
                                    Text("$alertCount application(s) avec autorisations sensibles déclarées", style = MaterialTheme.typography.bodySmall)
                                }
                                Divider()
                            }
                        }
                    }
                    TextButton(onClick = {
                        showClearHistoryConfirmation = true
                    }) { Text("Effacer l'historique") }
                    Text("Cet historique résume les analyses lancées depuis MK Explorer. Il ne prouve pas qu'une application est malveillante.", style = MaterialTheme.typography.bodySmall)
                } else if (showStorageScan) {
                    Text("Analyse locale du stockage", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Analyse le dossier sélectionné et ses sous-dossiers. Les éléments signalés sont des fichiers à examiner, pas des virus confirmés. Aucune donnée n’est envoyée sur Internet.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Button(
                        enabled = !isStorageScanning,
                        onClick = {
                            val selectedRoot = rootUri?.let { DocumentFile.fromTreeUri(context, it) }
                            if (selectedRoot == null) {
                                status = "Choisissez d’abord un dossier dans l’onglet Fichiers."
                            } else {
                                isStorageScanning = true
                                storageScanResult = null
                                coroutineScope.launch {
                                    val result = withContext(Dispatchers.IO) { scanStorageTree(selectedRoot) }
                                    storageScanResult = result
                                    isStorageScanning = false
                                }
                            }
                        }
                    ) { Text(if (isStorageScanning) "Analyse en cours…" else "Lancer l’analyse") }
                    if (isStorageScanning) Text("Parcours du dossier et de ses sous-dossiers…")
                    val onlineTarget = fileToCheckOnline
                    if (onlineTarget != null) {
                        AlertDialog(
                            onDismissRequest = { fileToCheckOnline = null },
                            title = { Text("Vérification en ligne") },
                            text = { Text("MK Explorer calculera l’empreinte SHA-256 du fichier et ouvrira VirusTotal pour rechercher une réputation connue. Le fichier lui-même ne sera pas envoyé. Continuer ?") },
                            confirmButton = {
                                TextButton(onClick = {
                                    fileToCheckOnline = null
                                    coroutineScope.launch {
                                        val hash = withContext(Dispatchers.IO) { sha256File(context, onlineTarget.uri) }
                                        if (hash == null) {
                                            status = "Impossible de lire le fichier pour calculer son empreinte."
                                        } else {
                                            try {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.virustotal.com/gui/search/$hash")))
                                            } catch (e: Exception) {
                                                status = "Ouverture de la vérification en ligne impossible."
                                            }
                                        }
                                    }
                                }) { Text("Continuer") }
                            },
                            dismissButton = { TextButton(onClick = { fileToCheckOnline = null }) { Text("Annuler") } }
                        )
                    }
                    storageScanResult?.let { result ->
                        Text("Résultat de l’analyse", style = MaterialTheme.typography.titleMedium)
                        Text("${result.fileCount} fichier(s) • ${result.folderCount} dossier(s)")
                        Text("Taille totale : ${formatSize(result.totalBytes)}")
                        Text("${result.hiddenCount} élément(s) masqué(s)")
                        Text("${result.findings.size} élément(s) à examiner")
                        if (result.truncated) {
                            Text("Analyse partielle : limite de 20 000 éléments atteinte.", style = MaterialTheme.typography.bodySmall)
                        }
                        if (result.findings.isEmpty()) {
                            Text("Aucun type de fichier ciblé par cette vérification heuristique n’a été trouvé.")
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                items(result.findings) { finding ->
                                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                        Text(finding.name, style = MaterialTheme.typography.bodyLarge)
                                        Text(finding.reason, style = MaterialTheme.typography.bodySmall)
                                        TextButton(onClick = { fileToCheckOnline = finding }) {
                                            Text("Vérifier la réputation en ligne")
                                        }
                                    }
                                    Divider()
                                }
                            }
                        }
                        Text(
                            "La vérification repère certains scripts, exécutables, paquets Android et doubles extensions. Elle ne lit pas le contenu des fichiers et ne remplace pas un antivirus.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                } else if (showSecurity) {
                    Text("Analyse locale des autorisations", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Cette vérification examine les autorisations sensibles déclarées par les applications accessibles au lanceur. Une autorisation déclarée n'est pas nécessairement accordée ; ce contrôle ne constitue pas une détection antivirus.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    val sensitivePermissions = setOf(
                        "android.permission.CAMERA",
                        "android.permission.RECORD_AUDIO",
                        "android.permission.ACCESS_FINE_LOCATION",
                        "android.permission.ACCESS_COARSE_LOCATION",
                        "android.permission.READ_CONTACTS",
                        "android.permission.WRITE_CONTACTS",
                        "android.permission.READ_SMS",
                        "android.permission.RECEIVE_SMS",
                        "android.permission.SEND_SMS",
                        "android.permission.READ_CALL_LOG",
                        "android.permission.WRITE_CALL_LOG",
                        "android.permission.READ_PHONE_STATE",
                        "android.permission.CALL_PHONE",
                        "android.permission.READ_EXTERNAL_STORAGE",
                        "android.permission.MANAGE_EXTERNAL_STORAGE",
                        "android.permission.REQUEST_INSTALL_PACKAGES"
                    )
                    val findings = installedApps.mapNotNull { app ->
                        val requested = try {
                            @Suppress("DEPRECATION")
                            context.packageManager.getPackageInfo(
                                app.packageName,
                                android.content.pm.PackageManager.GET_PERMISSIONS
                            ).requestedPermissions?.filter { it in sensitivePermissions } ?: emptyList()
                        } catch (e: Exception) {
                            emptyList()
                        }
                        if (requested.isEmpty()) null else app to requested
                    }
                    Text(
                        "${findings.size} application(s) avec au moins une autorisation sensible déclarée.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (findings.isEmpty()) {
                        Text("Aucune autorisation sensible de cette liste n'a été trouvée dans les applications visibles.")
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(findings) { finding ->
                                val app = finding.first
                                val permissions = finding.second
                                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                                    Text(app.label, style = MaterialTheme.typography.bodyLarge)
                                    Text(app.packageName, style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        permissions.joinToString(", ") { it.substringAfterLast(".") },
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    TextButton(onClick = {
                                        try {
                                            context.startActivity(Intent(
                                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                Uri.parse("package:${app.packageName}")
                                            ))
                                        } catch (e: Exception) {
                                            status = "Fiche système indisponible."
                                        }
                                    }) { Text("Vérifier dans Android") }
                                }
                                Divider()
                            }
                        }
                    }
                    Text(
                        "Limites : seules les applications visibles par Android et accessibles à cette version sont examinées. Une autorisation déclarée ne prouve pas un espionnage. Vérifiez les autorisations réellement accordées dans les paramètres Android.",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else if (showApps) {
                    Text("Applications installées", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = {
                        try { context.startActivity(Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)) }
                        catch (e: Exception) { status = "Réglages des applications indisponibles." }
                    }) { Text("Gérer les applications dans Android") }
                    Text("Applications accessibles depuis le lanceur Android.", style = MaterialTheme.typography.bodySmall)
                    if (installedApps.isEmpty()) {
                        Text("Aucune application de lancement trouvée.")
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(installedApps) { app ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(app.label, style = MaterialTheme.typography.bodyLarge)
                                        Text(app.packageName, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Column {
                                        TextButton(onClick = {
                                            val launch = context.packageManager.getLaunchIntentForPackage(app.packageName)
                                            if (launch != null) {
                                                try { context.startActivity(launch) }
                                                catch (e: Exception) { status = "Ouverture impossible." }
                                            } else status = "Cette application ne peut pas être lancée."
                                        }) { Text("Ouvrir") }
                                        TextButton(onClick = {
                                            try {
                                                context.startActivity(Intent(
                                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                    Uri.parse("package:${app.packageName}")
                                                ))
                                            } catch (e: Exception) { status = "Fiche système indisponible." }
                                        }) { Text("Informations") }
                                    }
                                }
                                Divider()
                            }
                        }
                    }
                    Text("La désactivation ou l'archivage dépend d'Android, du fabricant et de l'application. Consultez la fiche système pour connaître les actions autorisées.", style = MaterialTheme.typography.bodySmall)
                } else if (visibleFiles.isEmpty()) {
                    Text(
                        if (currentDirectory == null) "Sélectionnez un dossier pour afficher son contenu."
                        else if (searchText.isNotBlank()) "Aucun résultat pour cette recherche."
                        else "Ce dossier est vide ou son contenu n'est pas accessible."
                    )
                } else if (gridMode) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        gridItems(visibleFiles) { file ->
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    if (selectionMode) {
                                        if (file in selectedItems) selectedItems.remove(file) else selectedItems.add(file)
                                    } else if (file.isDirectory) {
                                        currentDirectory?.let { backStack.add(it) }
                                        currentDirectory = file
                                        folderLabel = file.name ?: "Dossier"
                                        selectedItems.clear()
                                        selectionMode = false
                                        searchText = ""
                                        status = "Dossier ouvert."
                                        refreshKey++
                                    } else {
                                        val extension = file.name?.substringAfterLast('.', "")?.lowercase().orEmpty()
                                        val mimeType = context.contentResolver.getType(file.uri)
                                            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "*/*"
                                        try {
                                            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                                setDataAndType(file.uri, mimeType)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(viewIntent, "Ouvrir le fichier avec"))
                                            status = "Ouverture du fichier..."
                                        } catch (_: Exception) { status = "Aucune application compatible trouvée pour ce fichier." }
                                    }
                                }.padding(10.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (file in selectedItems) MaterialTheme.colorScheme.secondaryContainer
                                        else MaterialTheme.colorScheme.surface
                                )
                            ) {
                                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(if (file.isDirectory) "📁" else "📄", style = MaterialTheme.typography.headlineMedium)
                                    Text(file.name ?: "Sans nom", style = MaterialTheme.typography.titleSmall, maxLines = 2)
                                    Text(if (file.isDirectory) "Dossier" else formatSize(file.length()), style = MaterialTheme.typography.bodySmall)
                                    if (selectionMode) Text(if (file in selectedItems) "✓ Sélectionné" else "Sélectionner", style = MaterialTheme.typography.labelSmall)
                                    TextButton(onClick = {
                                        val updated = favoritesPrefs.getStringSet("uris", emptySet())?.toMutableSet() ?: mutableSetOf()
                                        if (!updated.add(file.uri.toString())) updated.remove(file.uri.toString())
                                        favoritesPrefs.edit().putStringSet("uris", updated).apply()
                                        refreshKey++
                                    }) { Text(if (file.uri.toString() in favorites) "★" else "☆") }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                        items(visibleFiles) { file ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (selectionMode) {
                                            if (file in selectedItems) selectedItems.remove(file) else selectedItems.add(file)
                                        } else if (file.isDirectory) {
                                            currentDirectory?.let { backStack.add(it) }
                                            currentDirectory = file
                                            folderLabel = file.name ?: "Dossier"
                                            selectedItems.clear()
                                            selectionMode = false
                                            searchText = ""
                                            status = "Dossier ouvert."
                                            refreshKey++
                                        } else {
                                            val extension = file.name
                                                ?.substringAfterLast('.', "")
                                                ?.lowercase()
                                                .orEmpty()
                                            val mimeType = context.contentResolver.getType(file.uri)
                                                ?: MimeTypeMap.getSingleton()
                                                    .getMimeTypeFromExtension(extension)
                                                ?: "*/*"
                                            try {
                                                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                                    setDataAndType(file.uri, mimeType)
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                context.startActivity(
                                                    Intent.createChooser(viewIntent, "Ouvrir le fichier avec")
                                                )
                                                status = "Ouverture du fichier..."
                                                recordRecent(file)
                                                recordRecent(file)
                                            } catch (e: Exception) {
                                                status = "Aucune application compatible trouvée pour ce fichier."
                                            }
                                        }
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    if (selectionMode) TextButton(onClick = {
                                        if (file in selectedItems) selectedItems.remove(file) else selectedItems.add(file)
                                    }) { Text(if (file in selectedItems) "✓ Sélectionné" else "+ Sélectionner") }
                                    Text(
                                        (if (file.isDirectory) "📁 " else "📄 ") + (file.name ?: "Sans nom"),
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    Text(
                                        if (file.isDirectory) "Dossier • toucher pour ouvrir"
                                        else "Fichier • toucher pour ouvrir • modifié : " + SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(file.lastModified())),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Column {
                                    if (!file.isDirectory) {
                                        Text(formatSize(file.length()), style = MaterialTheme.typography.bodySmall)
                                    }
                                    TextButton(onClick = {
                                        val updated = favoritesPrefs.getStringSet("uris", emptySet())?.toMutableSet() ?: mutableSetOf()
                                        if (!updated.add(file.uri.toString())) updated.remove(file.uri.toString())
                                        favoritesPrefs.edit().putStringSet("uris", updated).apply()
                                        refreshKey++
                                        status = if (file.uri.toString() in updated) "Ajouté aux favoris." else "Retiré des favoris."
                                    }) { Text(if (file.uri.toString() in favorites) "★ Favori" else "☆ Favori") }
                                    TextButton(onClick = { detailsFile = file }) { Text("Détails") }
                                    if (!file.isDirectory) TextButton(onClick = {
                                        try {
                                            val send = Intent(Intent.ACTION_SEND).apply {
                                                type = context.contentResolver.getType(file.uri) ?: "*/*"
                                                putExtra(Intent.EXTRA_STREAM, file.uri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(send, "Partager avec"))
                                        } catch (_: Exception) { status = "Partage impossible." }
                                    }) { Text("Partager") }
                                    TextButton(onClick = {
                                        val parent = currentDirectory
                                        if (parent == null) status = "Aucun dossier de destination."
                                        else coroutineScope.launch {
                                            val ok = withContext(Dispatchers.IO) { createZipArchive(file, parent, context) }
                                            status = if (ok) "Archive ZIP créée." else "Création de l’archive impossible."
                                            refreshKey++
                                        }
                                    }) { Text("Compresser ZIP") }
                                    if (!file.isDirectory && file.name?.lowercase(Locale.ROOT)?.endsWith(".zip") == true) {
                                        TextButton(onClick = {
                                            val parent = currentDirectory
                                            if (parent == null) status = "Aucun dossier de destination."
                                            else coroutineScope.launch {
                                                val result = withContext(Dispatchers.IO) { extractZipArchive(file, parent, context) }
                                                status = if (result.first) "Archive extraite : ${result.second} élément(s)." else "Extraction impossible ou archive invalide."
                                                refreshKey++
                                            }
                                        }) { Text("Extraire ZIP") }
                                    }
                                    TextButton(onClick = {
                                        fileToTransfer = file
                                        transferMode = "Copier"
                                        destinationPicker.launch(null)
                                    }) { Text("Copier") }
                                    TextButton(onClick = {
                                        fileToTransfer = file
                                        showMoveConfirmation = true
                                    }) { Text("Déplacer") }
                                    TextButton(onClick = {
                                        fileToRename = file
                                        renameText = file.name ?: ""
                                    }) { Text("Renommer") }
                                    TextButton(onClick = {
                                        fileToDelete = file
                                    }) { Text("Supprimer") }
                                }
                            }
                            Divider()
                        }
                    }
                }
                Text(
                    "Protection : suppression uniquement après confirmation ; déplacement également confirmé.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

private fun matchesFileCategory(file: DocumentFile, category: String): Boolean {
    if (category == "Tout") return true
    if (file.isDirectory) return false
    val ext = file.name?.substringAfterLast('.', "")?.lowercase(Locale.ROOT) ?: ""
    return when (category) {
        "Images" -> ext in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "svg")
        "Vidéos" -> ext in setOf("mp4", "mkv", "avi", "mov", "webm", "3gp", "m4v")
        "Audio" -> ext in setOf("mp3", "wav", "aac", "flac", "ogg", "m4a", "opus")
        "Documents" -> ext in setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "rtf", "odt", "csv")
        "Archives" -> ext in setOf("zip", "rar", "7z", "tar", "gz")
        "APK" -> ext == "apk"
        else -> true
    }
}

private fun createZipArchive(source: DocumentFile, destination: DocumentFile, context: android.content.Context): Boolean {
    val baseName = (source.name ?: "archive").substringBeforeLast('.', source.name ?: "archive")
    val archive = try { destination.createFile("application/zip", "$baseName.zip") } catch (_: Exception) { null } ?: return false
    return try {
        val output = context.contentResolver.openOutputStream(archive.uri)
            ?: throw java.io.IOException("Unable to open ZIP output")
        ZipOutputStream(output.buffered()).use { zip ->
            fun addNode(node: DocumentFile, path: String) {
                val name = node.name ?: "element"
                val entryPath = if (path.isEmpty()) name else "$path/$name"
                if (node.isDirectory) {
                    zip.putNextEntry(ZipEntry("$entryPath/"))
                    zip.closeEntry()
                    node.listFiles().forEach { addNode(it, entryPath) }
                } else {
                    zip.putNextEntry(ZipEntry(entryPath))
                    val input = context.contentResolver.openInputStream(node.uri)
                        ?: throw java.io.IOException("Unable to read source file")
                    input.use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
            addNode(source, "")
        }
        true
    } catch (_: Exception) {
        try { archive.delete() } catch (_: Exception) { }
        false
    }
}

private fun extractZipArchive(archive: DocumentFile, destination: DocumentFile, context: android.content.Context): Pair<Boolean, Int> {
    var count = 0
    var totalBytes = 0L
    val created = mutableListOf<DocumentFile>()
    var failed = false
    try {
        val input = context.contentResolver.openInputStream(archive.uri) ?: return false to 0
        ZipInputStream(input.buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null && !failed) {
                count++
                if (count > 1000) {
                    failed = true
                    break
                }
                val raw = entry.name.replace('\\', '/')
                val parts = raw.split('/').filter { it.isNotBlank() }
                if (parts.isEmpty() || parts.any { it == "." || it == ".." }) {
                    failed = true
                    break
                }
                var parent = destination
                for (part in parts.dropLast(1)) {
                    val existing = parent.findFile(part)
                    if (existing != null) {
                        if (!existing.isDirectory) { failed = true; break }
                        parent = existing
                    } else {
                        val made = parent.createDirectory(part)
                        if (made == null) { failed = true; break }
                        created.add(made)
                        parent = made
                    }
                }
                if (failed) break
                val leaf = parts.last()
                if (entry.isDirectory || raw.endsWith("/")) {
                    val existing = parent.findFile(leaf)
                    if (existing != null) {
                        if (!existing.isDirectory) failed = true
                    } else {
                        val made = parent.createDirectory(leaf)
                        if (made == null) failed = true else created.add(made)
                    }
                } else {
                    if (parent.findFile(leaf) != null) {
                        failed = true
                    } else {
                        val target = parent.createFile("application/octet-stream", leaf)
                        if (target == null) {
                            failed = true
                        } else {
                            created.add(target)
                            val output = context.contentResolver.openOutputStream(target.uri)
                            if (output == null) {
                                failed = true
                            } else {
                                output.use { out ->
                                    val buffer = ByteArray(8192)
                                    while (true) {
                                        val read = zip.read(buffer)
                                        if (read < 0) break
                                        totalBytes += read
                                        if (totalBytes > 512L * 1024L * 1024L) {
                                            failed = true
                                            break
                                        }
                                        out.write(buffer, 0, read)
                                    }
                                }
                            }
                        }
                    }
                }
                zip.closeEntry()
                if (failed) break
                entry = zip.nextEntry
            }
        }
    } catch (_: Exception) {
        failed = true
    }
    if (failed) {
        created.asReversed().forEach { item -> try { item.delete() } catch (_: Exception) { } }
        return false to 0
    }
    return true to count
}

private fun sha256File(context: android.content.Context, uri: Uri): String? {
    return try {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = context.contentResolver.openInputStream(uri) ?: return null
        input.use { stream ->
            val buffer = ByteArray(8192)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    } catch (e: Exception) {
        null
    }
}

private fun scanStorageTree(root: DocumentFile): StorageScanResult {
    val pending = ArrayDeque<DocumentFile>()
    pending.add(root)
    var fileCount = 0
    var folderCount = 0
    var totalBytes = 0L
    var hiddenCount = 0
    var visited = 0
    val findings = mutableListOf<StorageFinding>()
    val executableExtensions = setOf("dex", "jar", "so", "sh", "js", "vbs", "bat", "cmd", "ps1", "exe", "scr", "com")
    val packageExtensions = setOf("apk")
    while (pending.isNotEmpty() && visited < 20000) {
        val directory = pending.removeFirst()
        val children = try { directory.listFiles() } catch (e: Exception) { emptyArray() }
        for (child in children) {
            if (visited >= 20000) break
            visited++
            val name = child.name ?: "Élément sans nom"
            if (name.startsWith(".")) hiddenCount++
            if (child.isDirectory) {
                folderCount++
                pending.add(child)
            } else {
                fileCount++
                totalBytes += child.length().coerceAtLeast(0L)
                val parts = name.lowercase(Locale.ROOT).split(".")
                val extension = parts.lastOrNull().orEmpty()
                val reason = when {
                    parts.size >= 3 &&
                        parts[parts.lastIndex - 1] in setOf("pdf", "jpg", "jpeg", "png", "mp3", "mp4", "doc", "docx") &&
                        extension in executableExtensions + packageExtensions ->
                        "Double extension pouvant masquer le type réel du fichier."
                    extension in executableExtensions -> "Fichier exécutable ou script : vérifier sa provenance."
                    extension in packageExtensions -> "Paquet Android (APK) : vérifier sa source avant installation."
                    else -> null
                }
                if (reason != null && findings.size < 200) findings.add(StorageFinding(name, reason, child.uri))
            }
        }
    }
    return StorageScanResult(fileCount, folderCount, totalBytes, hiddenCount, findings, visited >= 20000 || pending.isNotEmpty())
}

private fun isInsideSource(source: DocumentFile, destination: DocumentFile): Boolean {
    if (!source.isDirectory) return false
    var current: DocumentFile? = destination
    while (current != null) {
        if (current.uri == source.uri) return true
        current = current.parentFile
    }
    return false
}

private fun copyDocumentFile(
    source: DocumentFile,
    destinationDirectory: DocumentFile,
    context: android.content.Context
): Boolean {
    val name = source.name ?: return false
    if (destinationDirectory.findFile(name) != null) return false
    return try {
        if (source.isDirectory) {
            val newDirectory = destinationDirectory.createDirectory(name) ?: return false
            for (child in source.listFiles()) {
                if (!copyDocumentFile(child, newDirectory, context)) return false
            }
            true
        } else {
            val extension = name.substringAfterLast('.', "").lowercase()
            val mime = context.contentResolver.getType(source.uri)
                ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
                ?: "application/octet-stream"
            val target = destinationDirectory.createFile(mime, name) ?: return false
            val input = context.contentResolver.openInputStream(source.uri) ?: return false
            val output = context.contentResolver.openOutputStream(target.uri) ?: return false
            input.use { inputStream ->
                output.use { outputStream -> inputStream.copyTo(outputStream) }
            }
            true
        }
    } catch (e: Exception) {
        false
    }
}

private fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes o"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format("%.1f Ko", kb)
    val mb = kb / 1024.0
    return String.format("%.1f Mo", mb)
}

private fun securityScanSummary(context: android.content.Context): Pair<Int, Int> {
    val sensitivePermissions = setOf(
        "android.permission.CAMERA",
        "android.permission.RECORD_AUDIO",
        "android.permission.ACCESS_FINE_LOCATION",
        "android.permission.ACCESS_COARSE_LOCATION",
        "android.permission.READ_CONTACTS",
        "android.permission.WRITE_CONTACTS",
        "android.permission.READ_SMS",
        "android.permission.RECEIVE_SMS",
        "android.permission.SEND_SMS",
        "android.permission.READ_CALL_LOG",
        "android.permission.WRITE_CALL_LOG",
        "android.permission.READ_PHONE_STATE",
        "android.permission.CALL_PHONE",
        "android.permission.READ_EXTERNAL_STORAGE",
        "android.permission.MANAGE_EXTERNAL_STORAGE",
        "android.permission.REQUEST_INSTALL_PACKAGES"
    )
    val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val apps = context.packageManager.queryIntentActivities(launcherIntent, 0)
        .mapNotNull { it.activityInfo?.packageName }
        .filter { it != context.packageName }
        .distinct()
    val flagged = apps.count { packageName ->
        try {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(
                packageName,
                android.content.pm.PackageManager.GET_PERMISSIONS
            ).requestedPermissions?.any { it in sensitivePermissions } == true
        } catch (e: Exception) {
            false
        }
    }
    return apps.size to flagged
}
