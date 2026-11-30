package com.example.remedia.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.remedia.data.model.Sugerencia
import com.example.remedia.ui.theme.Borde
import com.example.remedia.ui.theme.Gris400
import com.example.remedia.ui.theme.Superficie
import com.example.remedia.ui.theme.TealPrimary
import com.example.remedia.ui.theme.TextoPrincipal
import com.example.remedia.ui.theme.TextoSecundario

private const val MAX_FILAS_VISIBLES = 4

/**
 * Barra de búsqueda en píldora, sin estado propio: el texto lo guarda quien la usa
 * (con remember en la pantalla) y aquí solo se reportan los cambios y el "buscar".
 *
 * [sugerencias] pinta un desplegable debajo mientras se escribe (autocompletado);
 * vacío = no se muestra nada.
 */
@Composable
fun BuscadorBar(
    texto: String,
    onTextoChange: (String) -> Unit,
    onBuscar: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Escribe el nombre del medicamento",
    sugerencias: List<Sugerencia> = emptyList(),
    onSugerenciaClick: (Sugerencia) -> Unit = {}
) {
    Column(modifier = modifier) {
        OutlinedTextField(
            value = texto,
            onValueChange = onTextoChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(50),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Superficie,
                unfocusedContainerColor = Superficie,
                focusedBorderColor = TealPrimary,
                unfocusedBorderColor = Borde
            ),
            placeholder = { Text(placeholder, color = Gris400) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = "Buscar", tint = Gris400) },
            trailingIcon = {
                if (texto.isNotEmpty()) {
                    IconButton(onClick = { onTextoChange("") }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Borrar texto", tint = Gris400)
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onBuscar() })
        )

        if (sugerencias.isNotEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                shape = RoundedCornerShape(16.dp),
                color = Superficie,
                shadowElevation = 4.dp
            ) {
                LazyColumn(
                    modifier = Modifier.heightIn(max = (minOf(sugerencias.size, MAX_FILAS_VISIBLES) * 56).dp)
                ) {
                    items(sugerencias, key = { it.expediente }) { sugerencia ->
                        FilaSugerencia(sugerencia, onClick = { onSugerenciaClick(sugerencia) })
                    }
                }
            }
        }
    }
}

@Composable
private fun FilaSugerencia(sugerencia: Sugerencia, onClick: () -> Unit) {
    Surface(onClick = onClick, color = Superficie, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Medication,
                contentDescription = null,
                tint = TealPrimary,
                modifier = Modifier.padding(end = 10.dp)
            )
            Column {
                Text(
                    text = sugerencia.nombre,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextoPrincipal
                )
                if (!sugerencia.principioActivo.isNullOrBlank()) {
                    Text(
                        text = sugerencia.principioActivo,
                        fontSize = 11.sp,
                        color = TextoSecundario
                    )
                }
            }
        }
    }
}