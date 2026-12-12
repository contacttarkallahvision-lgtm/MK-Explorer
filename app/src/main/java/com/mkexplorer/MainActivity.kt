package com.mkexplorer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MKExplorerApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MKExplorerApp() {
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                TopAppBar(title = { Text("MK Explorer 2.2") })
                Text("Votre espace de fichiers", style = MaterialTheme.typography.headlineSmall)
                Text("Les fonctions essentielles seront conçues pour fonctionner hors ligne.")
                Text("Les fonctions avancées pourront utiliser Internet lorsqu'il est disponible.")
                Text("Sécurité : toute suppression devra être confirmée avant exécution.")
            }
        }
    }
}
