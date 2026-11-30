package com.example.remedia.data.repository

import com.example.remedia.data.api.CalendarApi
import com.example.remedia.data.calendar.ConstructorEventoCalendario
import com.example.remedia.data.model.EventoCreado
import com.example.remedia.data.model.Recordatorio
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.io.IOException
import java.util.TimeZone

/** Error ya redactado para la persona (no expone detalles técnicos del servidor). */
class RecordatorioException(mensaje: String) : Exception(mensaje)

interface RecordatoriosRepository {
    /**
     * Crea el evento en el calendario principal de la cuenta a la que pertenece [token].
     * @throws RecordatorioException si Google rechaza la petición o no hay conexión.
     */
    suspend fun crear(token: String, recordatorio: Recordatorio): EventoCreado
}

class RecordatoriosRepositoryImpl(
    private val api: CalendarApi,
    private val zona: () -> TimeZone = { TimeZone.getDefault() }
) : RecordatoriosRepository {

    override suspend fun crear(token: String, recordatorio: Recordatorio): EventoCreado {
        val evento = ConstructorEventoCalendario.construir(recordatorio, zona())
        return try {
            val respuesta = api.crearEvento("Bearer $token", evento)
            EventoCreado(
                id = respuesta.id.orEmpty(),
                enlace = respuesta.htmlLink?.takeIf { it.startsWith("https://") }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            // Conserva el mensaje que devuelve Google para identificar la causa real
            // (por ejemplo: permiso insuficiente, API deshabilitada o datos inválidos).
            val detalleGoogle = runCatching {
                e.response()?.errorBody()?.string()
                    ?.let { cuerpo ->
                        org.json.JSONObject(cuerpo)
                            .optJSONObject("error")
                            ?.optString("message")
                            ?.takeIf { it.isNotBlank() }
                    }
            }.getOrNull()

            val mensaje = buildString {
                append(mensajeParaCodigo(e.code()))
                append(" (código ").append(e.code()).append(")")
                if (detalleGoogle != null) {
                    append("\nDetalle de Google: ").append(detalleGoogle)
                }
            }
            throw RecordatorioException(mensaje)
        } catch (e: IOException) {
            throw RecordatorioException("Sin conexión. Revisa tu internet e inténtalo de nuevo.")
        }
    }

    companion object {
        fun mensajeParaCodigo(codigo: Int): String = when (codigo) {
            401 -> "El permiso con Google venció. Vuelve a intentarlo."
            403 -> "Google Calendar rechazó la petición. Revisa que la API esté habilitada y " +
                "que tu cuenta sea usuario de prueba en Google Cloud."
            429 -> "Demasiados intentos seguidos. Espera un momento y vuelve a probar."
            in 500..599 -> "Google Calendar no responde ahora mismo. Inténtalo más tarde."
            else -> "No se pudo crear el recordatorio (error $codigo)."
        }
    }
}
