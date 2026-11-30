package com.example.remedia.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.remedia.data.model.Recordatorio
import com.example.remedia.data.repository.RecordatoriosRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface EstadoRecordatorio {
    data object Inactivo : EstadoRecordatorio
    /** Esperando el permiso de Google (o creando el evento una vez concedido). */
    data object Trabajando : EstadoRecordatorio
    data class Creado(val enlace: String?) : EstadoRecordatorio
    data class Error(val mensaje: String) : EstadoRecordatorio
}

/**
 * Crea recordatorios en Google Calendar. El token de acceso NO se guarda: dura una hora
 * y se pide de nuevo en cada recordatorio (si el permiso ya se concedió, Google lo
 * entrega sin mostrar nada). Solo se conserva el recordatorio pendiente para poder
 * reintentar sin volver a llenar el formulario.
 */
class RecordatorioViewModel(
    private val repository: RecordatoriosRepository,
    private val ahoraMillis: () -> Long = { System.currentTimeMillis() }
) : ViewModel() {

    private val _estado = MutableStateFlow<EstadoRecordatorio>(EstadoRecordatorio.Inactivo)
    val estado: StateFlow<EstadoRecordatorio> = _estado.asStateFlow()

    private var pendiente: Recordatorio? = null

    /** Valida el recordatorio. Devuelve true si se puede pedir el permiso a Google. */
    fun preparar(recordatorio: Recordatorio): Boolean {
        if (recordatorio.inicioMillis <= ahoraMillis()) {
            _estado.value = EstadoRecordatorio.Error("Elige una fecha y hora que todavía no hayan pasado.")
            return false
        }
        pendiente = recordatorio
        _estado.value = EstadoRecordatorio.Trabajando
        return true
    }

    /** Recordatorio guardado tras un error, para repetir el intento. */
    fun reintentar(): Boolean {
        val recordatorio = pendiente ?: return false
        return preparar(recordatorio)
    }

    fun permisoConcedido(token: String) {
        val recordatorio = pendiente ?: return
        _estado.value = EstadoRecordatorio.Trabajando
        viewModelScope.launch {
            _estado.value = try {
                val evento = repository.crear(token, recordatorio)
                pendiente = null
                EstadoRecordatorio.Creado(evento.enlace)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                EstadoRecordatorio.Error(e.message ?: "No se pudo crear el recordatorio.")
            }
        }
    }

    fun permisoFallido(mensaje: String) {
        _estado.value = EstadoRecordatorio.Error(mensaje)
    }

    fun cerrar() {
        pendiente = null
        _estado.value = EstadoRecordatorio.Inactivo
    }
}

class RecordatorioViewModelFactory(
    private val repository: RecordatoriosRepository
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(RecordatorioViewModel::class.java)) {
            "ViewModel no soportado: ${modelClass.name}"
        }
        return RecordatorioViewModel(repository) as T
    }
}
