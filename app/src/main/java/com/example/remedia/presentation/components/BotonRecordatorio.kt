package com.example.remedia.presentation.components

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.IntentSenderRequest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.remedia.data.calendar.ConstructorEventoCalendario
import com.example.remedia.data.model.Medicamento
import com.example.remedia.data.model.Recordatorio
import com.example.remedia.data.network.CalendarClient
import com.example.remedia.data.repository.RecordatoriosRepositoryImpl
import com.example.remedia.presentation.viewmodel.EstadoRecordatorio
import com.example.remedia.presentation.viewmodel.RecordatorioViewModel
import com.example.remedia.presentation.viewmodel.RecordatorioViewModelFactory
import com.example.remedia.ui.theme.TealPrimary
import com.example.remedia.ui.theme.TextoCuerpo
import com.example.remedia.ui.theme.TextoPrincipal
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Permiso mínimo: solo crear/editar eventos, sin leer el resto del calendario. */
private const val SCOPE_EVENTOS = "https://www.googleapis.com/auth/calendar.events"

/**
 * Botón "Recordar" de la ficha: abre el formulario, pide el permiso a Google y crea
 * el evento (con sus notificaciones) en Google Calendar. Es autosuficiente: crea su
 * propio ViewModel, así no cambia la navegación ni MainActivity.
 */
@Composable
fun BotonRecordatorio(med: Medicamento, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val vm: RecordatorioViewModel = viewModel(
        factory = remember { RecordatorioViewModelFactory(RecordatoriosRepositoryImpl(CalendarClient.api)) }
    )
    val estado by vm.estado.collectAsStateWithLifecycle()
    var mostrarFormulario by remember { mutableStateOf(false) }

    // Resultado de la pantalla de permisos de Google (solo aparece la primera vez).
    val lanzador = androidx.activity.compose.rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { resultado ->
        try {
            val token = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(resultado.data)
                .accessToken
            if (token != null) vm.permisoConcedido(token)
            else vm.permisoFallido("Google no entregó el permiso. Inténtalo de nuevo.")
        } catch (e: ApiException) {
            vm.permisoFallido(mensajeDeFallo(e))
        }
    }

    fun pedirPermiso() {
        val solicitud = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(SCOPE_EVENTOS)))
            .build()
        Identity.getAuthorizationClient(context)
            .authorize(solicitud)
            .addOnSuccessListener { resultado ->
                val intencion = resultado.pendingIntent
                if (resultado.hasResolution() && intencion != null) {
                    lanzador.launch(IntentSenderRequest.Builder(intencion.intentSender).build())
                } else {
                    val token = resultado.accessToken
                    if (token != null) vm.permisoConcedido(token)
                    else vm.permisoFallido("Google no entregó el permiso. Inténtalo de nuevo.")
                }
            }
            .addOnFailureListener { vm.permisoFallido(mensajeDeFallo(it)) }
    }

    Surface(
        onClick = { mostrarFormulario = true },
        modifier = modifier
            .padding(start = 10.dp)
            .size(52.dp),
        shape = RoundedCornerShape(50),
        color = Color.White,
        border = androidx.compose.foundation.BorderStroke(1.5.dp, TealPrimary),
        shadowElevation = 2.dp
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(
                imageVector = Icons.Outlined.NotificationsActive,
                contentDescription = "Crear recordatorio en Google Calendar",
                tint = TealPrimary,
                modifier = Modifier.size(24.dp)
            )
        }
    }

    if (mostrarFormulario) {
        DialogoRecordatorio(
            med = med,
            onCancelar = { mostrarFormulario = false },
            onConfirmar = { recordatorio ->
                mostrarFormulario = false
                if (vm.preparar(recordatorio)) pedirPermiso()
            }
        )
    }

    when (val actual = estado) {
        EstadoRecordatorio.Inactivo -> Unit
        EstadoRecordatorio.Trabajando -> AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            title = { Text("Creando recordatorio…") },
            text = { CircularProgressIndicator(color = TealPrimary) }
        )
        is EstadoRecordatorio.Creado -> AlertDialog(
            onDismissRequest = vm::cerrar,
            title = { Text("Recordatorio creado") },
            text = { Text("Quedó en tu Google Calendar con sus notificaciones.") },
            confirmButton = { TextButton(onClick = vm::cerrar) { Text("Listo") } },
            dismissButton = {
                val enlace = actual.enlace
                if (enlace != null) {
                    TextButton(onClick = {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(enlace)))
                        } catch (_: ActivityNotFoundException) {
                        }
                        vm.cerrar()
                    }) { Text("Abrir en Calendar") }
                }
            }
        )
        is EstadoRecordatorio.Error -> AlertDialog(
            onDismissRequest = vm::cerrar,
            title = { Text("No se pudo crear") },
            text = { Text(actual.mensaje) },
            confirmButton = {
                TextButton(onClick = { if (vm.reintentar()) pedirPermiso() }) { Text("Reintentar") }
            },
            dismissButton = { TextButton(onClick = vm::cerrar) { Text("Cerrar") } }
        )
    }
}

private fun mensajeDeFallo(e: Exception): String =
    if (e is ApiException && e.statusCode == CommonStatusCodes.DEVELOPER_ERROR) {
        "La app no coincide con el cliente de Google Cloud (revisa el nombre del paquete y el SHA-1)."
    } else if (e is ApiException && e.statusCode == CommonStatusCodes.CANCELED) {
        "Cancelaste el permiso de Google Calendar."
    } else {
        val codigo = if (e is ApiException) " (código ${e.statusCode})" else ""
        val detalle = e.message?.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()
        "No se pudo obtener el permiso de Google$codigo$detalle. Inténtalo de nuevo."
    }

private val AVISOS = listOf(0 to "Al momento", 60 to "1 hora antes", 1440 to "1 día antes", 4320 to "3 días antes")
private val REPETICIONES = listOf<Int?>(null, 15, 30, 60, 90)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DialogoRecordatorio(
    med: Medicamento,
    onCancelar: () -> Unit,
    onConfirmar: (Recordatorio) -> Unit
) {
    val zona = remember { TimeZone.getDefault() }
    val ahora = remember { System.currentTimeMillis() }
    val hoyUtc = remember { ConstructorEventoCalendario.diaComoUtc(ahora, zona) }

    val fechaState = rememberDatePickerState(
        initialSelectedDateMillis = ConstructorEventoCalendario.diaComoUtc(ahora, zona, diasExtra = 1),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis >= hoyUtc
        }
    )
    val horaState = rememberTimePickerState(initialHour = 9, initialMinute = 0, is24Hour = false)
    var verFecha by remember { mutableStateOf(false) }
    var verHora by remember { mutableStateOf(false) }
    var repetirCada by remember { mutableStateOf<Int?>(null) }
    var repeticiones by remember { mutableStateOf(6) }
    val avisos = remember { mutableStateListOf(1440, 60) }

    val fechaUtc = fechaState.selectedDateMillis ?: hoyUtc
    val inicio = ConstructorEventoCalendario.combinar(fechaUtc, horaState.hour, horaState.minute, zona)
    val locale = Locale.forLanguageTag("es-CO")
    val textoFecha = SimpleDateFormat("EEE d 'de' MMM yyyy", locale)
        .apply { timeZone = TimeZone.getTimeZone("UTC") }.format(fechaUtc)
    val textoHora = SimpleDateFormat("h:mm a", locale).apply { timeZone = zona }.format(inicio)

    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text("Recordar reclamar", color = TextoPrincipal) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(med.nombre, fontSize = 14.sp, color = TextoCuerpo)
                Text("¿Cuándo?", fontSize = 12.sp, color = TextoCuerpo)
                OutlinedButton(onClick = { verFecha = true }) { Text(textoFecha) }
                OutlinedButton(onClick = { verHora = true }) { Text(textoHora) }

                Text("Repetir", fontSize = 12.sp, color = TextoCuerpo)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    REPETICIONES.forEach { dias ->
                        FilterChip(
                            selected = repetirCada == dias,
                            onClick = { repetirCada = dias },
                            label = { Text(if (dias == null) "Una vez" else "Cada $dias días") }
                        )
                    }
                }
                if (repetirCada != null) {
                    Text("Cuántas entregas", fontSize = 12.sp, color = TextoCuerpo)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(3, 6, 12).forEach { veces ->
                            FilterChip(
                                selected = repeticiones == veces,
                                onClick = { repeticiones = veces },
                                label = { Text("$veces") }
                            )
                        }
                    }
                }

                Text("Avisarme", fontSize = 12.sp, color = TextoCuerpo)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AVISOS.forEach { (minutos, etiqueta) ->
                        FilterChip(
                            selected = minutos in avisos,
                            onClick = { if (minutos in avisos) avisos.remove(minutos) else avisos.add(minutos) },
                            label = { Text(etiqueta) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirmar(
                    Recordatorio(
                        medicamento = med.nombre,
                        laboratorio = med.laboratorio,
                        presentacion = med.formaFarmaceutica,
                        expediente = med.expediente,
                        inicioMillis = inicio,
                        repetirCadaDias = repetirCada,
                        repeticiones = repeticiones,
                        avisosMinutos = avisos.toList()
                    )
                )
            }) { Text("Crear en Calendar") }
        },
        dismissButton = { TextButton(onClick = onCancelar) { Text("Cancelar") } }
    )

    if (verFecha) {
        DatePickerDialog(
            onDismissRequest = { verFecha = false },
            confirmButton = { TextButton(onClick = { verFecha = false }) { Text("Aceptar") } }
        ) { DatePicker(state = fechaState) }
    }

    if (verHora) {
        AlertDialog(
            onDismissRequest = { verHora = false },
            confirmButton = { TextButton(onClick = { verHora = false }) { Text("Aceptar") } },
            text = { TimePicker(state = horaState) }
        )
    }
}
