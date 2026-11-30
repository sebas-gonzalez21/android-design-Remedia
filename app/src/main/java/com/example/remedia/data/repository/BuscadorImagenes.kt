package com.example.remedia.data.repository

import com.example.remedia.data.api.GoogleImageSearchApi
import com.example.remedia.data.api.SerperImageSearchApi
import com.example.remedia.data.dto.SerperImagenesPeticion
import com.example.remedia.data.model.Medicamento
import kotlinx.coroutines.CancellationException

/**
 * Fotos reales del envase, por fuera de lo que INVIMA entrega. A diferencia de
 * pedirle a un LLM que "proponga" una URL (puede alucinar un link que no
 * existe), esto hace una búsqueda de imágenes de verdad: las URLs que llegan
 * ya fueron indexadas por Google, aunque de todos modos [ImagenProducto] las
 * vuelve a verificar antes de mostrarlas (pueden haber cambiado o caído).
 */
interface BuscadorImagenes {
    suspend fun buscar(medicamento: Medicamento): List<String>
}

/** Sin key/cx configurados, o en tests: no hace nada y por tanto no cuesta nada. */
object BuscadorImagenesVacio : BuscadorImagenes {
    override suspend fun buscar(medicamento: Medicamento): List<String> = emptyList()
}

class BuscadorImagenesGoogle(
    private val api: GoogleImageSearchApi,
    private val key: String,
    private val cx: String
) : BuscadorImagenes {

    override suspend fun buscar(medicamento: Medicamento): List<String> {
        if (key.isBlank() || cx.isBlank()) return emptyList()
        val consulta = "${medicamento.nombre} ${medicamento.laboratorio} caja medicamento Colombia"

        return try {
            api.buscarImagenes(key = key, cx = cx, consulta = consulta)
                .items.orEmpty()
                .mapNotNull { it.link?.trim() }
                .filter { it.startsWith("https://", ignoreCase = true) }
                .distinct()
                .take(MAX_IMAGENES)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList() // Sin foto real es un resultado valido, no un error.
        }
    }

    private companion object {
        const val MAX_IMAGENES = 3
    }
}

/**
 * Lo mismo que [BuscadorImagenesGoogle], pero por Serper (Google Imágenes por
 * API). Es la opción que funciona hoy: Google ya no da acceso a Custom Search
 * a proyectos nuevos.
 */
class BuscadorImagenesSerper(
    private val api: SerperImageSearchApi,
    private val key: String
) : BuscadorImagenes {

    override suspend fun buscar(medicamento: Medicamento): List<String> {
        if (key.isBlank()) return emptyList()
        val consulta = "${medicamento.nombre} ${medicamento.laboratorio} caja medicamento Colombia"

        return try {
            api.buscarImagenes(key = key, peticion = SerperImagenesPeticion(q = consulta))
                .images.orEmpty()
                .mapNotNull { it.imageUrl?.trim() }
                .filter { it.startsWith("https://", ignoreCase = true) }
                .distinct()
                .take(MAX_IMAGENES)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList() // Sin foto real es un resultado valido, no un error.
        }
    }

    private companion object {
        const val MAX_IMAGENES = 3
    }
}
