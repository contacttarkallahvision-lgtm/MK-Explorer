package com.mkexplorer

import android.net.Uri
import android.content.Intent
import android.webkit.MimeTypeMap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile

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
    var rootUri by remember { mutableStateOf<Uri?>(null) }
    var currentDirectory by remember { mutableStateOf<DocumentFile?>(null) }
    var folderLabel by remember { mutableStateOf("Aucun dossier sélectionné") }
    var status by remember { mutableStateOf("Choisissez un dossier pour commencer.") }
    var searchText by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf("Nom") }
    val backStack = remember { mutableStateListOf<DocumentFile>() }
    var refreshKey by remember { mutableStateOf(0) }
    var fileToRename by remember { mutableStateOf<DocumentFile?>(null) }
    var renameText by remember { mutableStateOf("") }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
                rootUri = uri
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

    val visibleFiles = remember(currentDirectory, refreshKey, searchText, sortMode) {
        val files = currentDirectory?.listFiles()?.toList() ?: emptyList()
        val matching = files.filter {
            (it.name ?: "").contains(searchText.trim(), ignoreCase = true)
        }
        val sorted = when (sortMode) {
            "Taille" -> matching.sortedByDescending { if (it.isDirectory) -1L else it.length() }
            "Date" -> matching.sortedByDescending { it.lastModified() }
            else -> matching.sortedBy { it.name ?: "" }
        }
        sorted.sortedByDescending { it.isDirectory }
    }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TopAppBar(title = { Text("MK Explorer 2.2") })
                Text("Explorateur de fichiers", style = MaterialTheme.typography.headlineSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { folderPicker.launch(null) }) {
                        Text("Choisir un dossier")
                    }
                    if (backStack.isNotEmpty()) {
                        Button(onClick = {
                            currentDirectory = backStack.removeAt(backStack.lastIndex)
                            searchText = ""
                            status = "Dossier précédent."
                            refreshKey++
                        }) {
                            Text("Retour")
                        }
                    }
                }
                Text(folderLabel, style = MaterialTheme.typography.titleMedium)
                Text(
                    currentDirectory?.name ?: "Aucun emplacement ouvert",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(status, style = MaterialTheme.typography.bodySmall)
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
                Divider()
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
                                    !newName.contains("/") && !newName.contains("\\\\")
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
                if (visibleFiles.isEmpty()) {
                    Text(
                        if (currentDirectory == null) "Sélectionnez un dossier pour afficher son contenu."
                        else if (searchText.isNotBlank()) "Aucun résultat pour cette recherche."
                        else "Ce dossier est vide ou son contenu n'est pas accessible."
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(visibleFiles) { file ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (file.isDirectory) {
                                            currentDirectory?.let { backStack.add(it) }
                                            currentDirectory = file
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
                                            } catch (e: Exception) {
                                                status = "Aucune application compatible trouvée pour ce fichier."
                                            }
                                        }
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        (if (file.isDirectory) "📁 " else "📄 ") + (file.name ?: "Sans nom"),
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    Text(
                                        if (file.isDirectory) "Dossier • toucher pour ouvrir"
                                        else "Fichier • toucher pour ouvrir • modifié : ${file.lastModified()}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Column {
                                    if (!file.isDirectory) {
                                        Text(formatSize(file.length()), style = MaterialTheme.typography.bodySmall)
                                    }
                                    TextButton(onClick = {
                                        fileToRename = file
                                        renameText = file.name ?: ""
                                    }) { Text("Renommer") }
                                }
                            }
                            Divider()
                        }
                    }
                }
                Text(
                    "Protection : le renommage est disponible. La suppression reste désactivée sans confirmation.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

private fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes o"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format("%.1f Ko", kb)
    val mb = kb / 1024.0
    return String.format("%.1f Mo", mb)
}
