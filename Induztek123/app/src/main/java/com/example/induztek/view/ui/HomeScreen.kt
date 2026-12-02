package com.example.induztek.view.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.induztek.navegations.MenuItem
import com.example.induztek.navegations.Routes
import com.example.induztek.viewmodels.GithubViewModel

@Composable
fun HomeScreen(
    userName: String,
    items: List<MenuItem>,
    onNavigate: (String) -> Unit,
    githubViewModel: GithubViewModel = viewModel()
) {
    val github by githubViewModel.estado.collectAsStateWithLifecycle()
    val resultado = github.resultado
    val error = github.error

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Hola, $userName", style = MaterialTheme.typography.headlineMedium)
        Text("¿Qué deseas hacer?", style = MaterialTheme.typography.bodyLarge)

        // Accesos rápidos (mismos destinos que el menú lateral, excepto Inicio)
        items.filter { it.route != Routes.HOME }.forEach { item ->
            Card(
                onClick = { onNavigate(item.route) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(item.icon, contentDescription = null, modifier = Modifier.size(32.dp))
                    Spacer(Modifier.width(16.dp))
                    Text(item.label, style = MaterialTheme.typography.titleMedium)
                }
            }
        }

        // API EXTERNA (GitHub) consumida con Retrofit
        Text("Desarrollador en GitHub", style = MaterialTheme.typography.titleMedium)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = github.usuario,
                    onValueChange = githubViewModel::onUsuarioChange,
                    label = { Text("Usuario de GitHub") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = githubViewModel::buscar,
                    enabled = !github.cargando
                ) { Text("Buscar") }

                if (github.cargando) {
                    CircularProgressIndicator()
                } else if (error != null) {
                    Text(error, color = MaterialTheme.colorScheme.error)
                } else if (resultado != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(
                            model = resultado.avatarUrl,
                            contentDescription = "Foto de ${resultado.login}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                        )
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(
                                resultado.name ?: resultado.login,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text("@${resultado.login}")
                            Text("${resultado.publicRepos} repositorios públicos")
                        }
                    }
                }
            }
        }
    }
}