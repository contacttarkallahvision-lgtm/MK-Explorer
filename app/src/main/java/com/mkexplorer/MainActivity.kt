package com.mkexplorer

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MKExplorerApp() }
    }
}

private data class FileEntry(
    val name: String,
    val kind: String,
    val detail: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MKExplorerApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var folderLabel by remember { mutableStateOf("Aucun dossier sélectionné") }
    var status by remember { mutableStateOf("Choisissez un dossier pour commencer.") }
    val entries = remember { mutableStateListOf<FileEntry>() }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
                val root = DocumentFile.fromTreeUri(context, uri)
                folderLabel = root?.name ?: "Dossier sélectionné"
                entries.clear()
                root?.listFiles()
                    ?.sortedWith(compareByDescending<DocumentFile> { it.isDirectory }.thenBy { it.name ?: "" })
                    ?.forEach { document ->
                        entries.add(
                            FileEntry(
                                name = document.name ?: "Sans nom",
                                kind = if (document.isDirectory) "Dossier" else "Fichier",
                                detail = if (document.isDirectory) "Dossier" else "${document.length()} octets"
                            )
                        )
                    }
                status = "${entries.size} élément(s) affiché(s)."
            } catch (e: Exception) {
                status = "Impossible d'accéder à ce dossier : vérifiez les autorisations."
            }
        }
    }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TopAppBar(title = { Text("MK Explorer 2.2") })
                Text("Explorateur de fichiers", style = MaterialTheme.typography.headlineSmall)
                Button(onClick = { folderPicker.launch(null) }) {
                    Text("Choisir un dossier")
                }
                Text(folderLabel, style = MaterialTheme.typography.titleMedium)
                Text(status, style = MaterialTheme.typography.bodySmall)
                Divider()
                if (entries.isEmpty()) {
                    Text("Aucun élément à afficher. Sélectionnez un dossier.")
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(entries) { entry ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.name, style = MaterialTheme.typography.bodyLarge)
                                    Text(entry.kind, style = MaterialTheme.typography.bodySmall)
                                }
                                Text(entry.detail, style = MaterialTheme.typography.bodySmall)
                            }
                            Divider()
                        }
                    }
                }
                Text(
                    "Protection : cette première version ne supprime ni ne modifie aucun fichier.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
