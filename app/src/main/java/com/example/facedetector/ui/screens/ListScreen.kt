/**
 * ListScreen.kt
 *
 * Pantalla que muestra la lista de todos los rostros registrados en la base de datos.
 *
 * Responsabilidades:
 * - Obtener lista completa de rostros registrados
 * - Mostrar información básica de cada persona (foto, nombre, DNI)
 * - Permitir navegación a pantalla de detalle al hacer clic
 * - Mostrar mensaje cuando no hay registros
 *
 * Arquitectura:
 * - UI Layer: Lista scrolleable con items clicables
 * - Se comunica con ListViewModel para obtener datos
 * - Observa cambios en la BD en tiempo real (Flow)
 *
 * Componentes:
 * - LazyColumn para lista eficiente y scrolleable
 * - FaceListItem para cada registro individual
 * - Estado vacío cuando no hay datos
 */
package com.example.facedetector.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.facedetector.data.FaceEntity
import com.example.facedetector.viewmodel.ListViewModel

/**
 * Composable principal de la pantalla de lista.
 *
 * @param onNavigateBack Callback para volver a pantalla anterior
 * @param onNavigateToDetail Callback para navegar al detalle (recibe DNI)
 * @param viewModel ViewModel que proporciona la lista de rostros
 *
 * Características:
 * - Lista reactiva (se actualiza automáticamente si cambia BD)
 * - Muestra mensaje si está vacía
 * - Cada item es clicable para ver detalles
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListScreen(
    onNavigateBack: () -> Unit,
    onNavigateToDetail: (String) -> Unit,
    viewModel: ListViewModel = viewModel()
) {
    val faces by viewModel.faces.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Rostros Registrados") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, "Volver")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    ) { paddingValues ->
        if (faces.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "No hay rostros registrados",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(faces) { face ->
                    FaceListItem(
                        face = face,
                        onClick = { onNavigateToDetail(face.dni) }
                    )
                }
            }
        }
    }
}

/**
 * Item individual de la lista de rostros.
 *
 * @param face Datos del rostro a mostrar
 * @param onClick Callback cuando se hace clic en el item
 *
 * Muestra:
 * - Foto miniatura (80x80dp)
 * - Nombre en negrita
 * - DNI debajo del nombre
 */
@Composable
fun FaceListItem(
    face: FaceEntity,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Imagen
            val bitmap = BitmapFactory.decodeByteArray(
                face.imagenBytes,
                0,
                face.imagenBytes.size
            )

            Card(
                modifier = Modifier.size(80.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Foto de ${face.nombre}",
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            // Información
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = face.nombre,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "DNI: ${face.dni}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
