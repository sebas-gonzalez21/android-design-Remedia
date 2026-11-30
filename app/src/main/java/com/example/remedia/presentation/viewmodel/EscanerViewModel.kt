package com.example.remedia.presentation.viewmodel

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Estado del escáner, separado de CameraX y de ML Kit.
 *
 * El analizador de imágenes solo entrega texto; este ViewModel decide cuál línea
 * es el nombre del medicamento, guarda el OCR completo como contexto y permite
 * al usuario corregir el texto antes de buscar. Así la lógica se prueba sin
 * cámara y la pantalla no acumula estado propio.
 */
class EscanerViewModel : ViewModel() {

    private val _textoDetectado = MutableStateFlow("")
    val textoDetectado: StateFlow<String> = _textoDetectado.asStateFlow()

    private val _estado = MutableStateFlow<EstadoUi<TextoEscaneado>>(EstadoUi.Vacio)
    val estado: StateFlow<EstadoUi<TextoEscaneado>> = _estado.asStateFlow()

    /** Últimas líneas útiles del OCR, sin recortar: sirven como contexto de respaldo. */
    private val lineasCrudas = ArrayDeque<String>()

    /**
     * El OCR va entregando resultados; guardamos el mejor sin confirmarlo todavía.
     * Se conserva el texto anterior cuando el nuevo candidato es peor: evita que
     * el nombre mostrado parpadee mientras la cámara se enfoca.
     */
    fun onTextoReconocido(textos: List<String>) {
        val utiles = textos.map { it.trim() }.filter { it.isNotBlank() }
        if (utiles.isNotEmpty()) {
            lineasCrudas.addAll(utiles)
            while (lineasCrudas.size > MAX_LINEAS) lineasCrudas.removeFirst()
        }

        val actual = _textoDetectado.value
        // Mejor candidato de ESTE frame, sin compararlo con lo ya mostrado.
        val delFrame = TextoMedicamentoExtractor.extraer(textos) ?: return

        if (actual.isBlank() || delFrame == actual) {
            framesSinActual = 0
            _textoDetectado.value = delFrame
            return
        }

        val elegido = TextoMedicamentoExtractor.extraer(textos, actual)
        if (elegido != null && elegido != actual) {
            framesSinActual = 0
            _textoDetectado.value = elegido
            return
        }

        // El nombre anterior "gana" por puntaje, pero si ya no aparece en la
        // cámara durante varios frames seguidos es porque el usuario cambió de
        // caja: se acepta la nueva lectura en vez de quedarse pegado al primero.
        if (TextoMedicamentoExtractor.contiene(textos, actual)) {
            framesSinActual = 0
        } else if (++framesSinActual >= FRAMES_PARA_CAMBIAR) {
            framesSinActual = 0
            lineasCrudas.clear()
            lineasCrudas.addAll(utiles)
            _textoDetectado.value = delFrame
        }
    }

    /** Frames seguidos en los que el nombre mostrado ya no está en la cámara. */
    private var framesSinActual = 0

    /** El usuario corrige el nombre leído antes de confirmar. */
    fun actualizarTexto(texto: String) {
        val limpio = texto.trim()
        if (limpio.isNotBlank()) _textoDetectado.value = limpio
    }

    /** El obturador confirma el texto que estaba en el visor, junto con su contexto. */
    fun capturar() {
        val texto = _textoDetectado.value
        _estado.value = if (texto.isBlank()) {
            EstadoUi.Vacio
        } else {
            val crudo = lineasCrudas.joinToString(" | ")
            EstadoUi.Exito(
                TextoEscaneado(
                    consulta = texto,
                    // Siempre viaja el OCR completo: con key configurada, el
                    // repositorio usa Gemini sobre este texto antes de buscar.
                    contexto = crudo.ifBlank { texto }
                )
            )
        }
    }

    fun onPermisoConcedido() {
        if (_estado.value !is EstadoUi.Exito) _estado.value = EstadoUi.Vacio
    }

    fun onPermisoDenegado() {
        if (_estado.value !is EstadoUi.Exito) {
            _estado.value = EstadoUi.Error(
                "Necesitamos permiso de cámara para leer el nombre. Actívalo en Ajustes o toca Reintentar."
            )
        }
    }

    fun onCamaraError(causa: String?) {
        val detalle = causa?.trim()?.takeUnless { it.isBlank() }?.let { " ($it)" }.orEmpty()
        _estado.value = EstadoUi.Error(
            "No se pudo abrir la cámara.$detalle Cierra otra app que la esté usando e inténtalo de nuevo."
        )
    }

    /** "Reintentar" y "Escribir el nombre" vuelven al visor limpio. */
    fun reiniciar() {
        _textoDetectado.value = ""
        lineasCrudas.clear()
        framesSinActual = 0
        _estado.value = EstadoUi.Vacio
    }

    private companion object {
        const val MAX_LINEAS = 12
        /** ~1 segundo de frames del OCR sin ver el nombre anterior. */
        const val FRAMES_PARA_CAMBIAR = 4
    }
}
