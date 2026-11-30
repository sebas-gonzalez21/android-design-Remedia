package com.example.remedia.data.repository

import com.example.remedia.data.api.MedicamentosApi
import com.example.remedia.data.dto.MedicamentoDto
import com.example.remedia.data.model.Medicamento
import com.example.remedia.data.model.Sugerencia
import com.example.remedia.data.network.RetrofitClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.Normalizer
import java.util.Locale

private val MARCAS_DIACRITICAS = Regex("\\p{M}+")
private val ESPACIOS_MULTIPLES = Regex("\\s+")
private val CARACTERES_RUIDO = Regex("[^A-Z0-9 ]")

/** Palabras que aparecen en la caja pero que no identifican el producto. */
private val PALABRAS_RUIDO = setOf(
    "ALVIO", "DOLOR", "GENERAL", "TABLETA", "TABLETAS", "CAPSULA", "CAPSULAS",
    "COMPRIMIDO", "GRANULADO", "POLVO", "SOLUCION", "INYECTABLE", "GOTAS",
    "CREMA", "UNGUENTO", "JARABE", "SUSPENSION", "CAJA", "FRASCO", "SOBRE",
    "BLISTER", "MG", "ML", "MCG", "UI", "DEL", "LAS", "LOS", "CON", "PARA", "POR"
)

/** Tope de peticiones de respaldo para no castigar la API con texto ruidoso. */
private const val MAX_CANDIDATOS = 5

private const val SELECT_SUGERENCIA = "expediente,producto,principioactivo"
private const val LIMITE_SUGERENCIA = 30
private const val MAX_SUGERENCIAS = 6
private const val MIN_LARGO_SUGERENCIA = 2
private const val PREFIJO_TOLERANTE = 3

/** Normaliza acentos, mayúsculas y espacios; se usa para comparar catálogos. */
internal fun normalizarTexto(texto: String?): String? =
    texto?.trim()
        ?.let { Normalizer.normalize(it, Normalizer.Form.NFD) }
        ?.replace(MARCAS_DIACRITICAS, "")
        ?.replace(ESPACIOS_MULTIPLES, " ")
        ?.uppercase(Locale.ROOT)
        ?.takeIf { it.isNotBlank() }

/**
 * Palabras útiles de una consulta, ordenadas por tamaño. El OCR suele entregar
 * frases largas con ruido; las palabras más largas suelen ser el nombre comercial
 * (por ejemplo, "Aspirina" dentro de "... Alvio Del Dolor General Aspirina ...").
 */
internal fun candidatosDeBusqueda(texto: String): List<String> =
    normalizarTexto(texto)
        ?.replace(CARACTERES_RUIDO, " ")
        ?.split(ESPACIOS_MULTIPLES)
        ?.filter { token ->
            val letras = token.count { it.isLetter() }
            val digitos = token.count { it.isDigit() }
            token.length >= 3 && letras >= 3 && digitos <= letras && token !in PALABRAS_RUIDO
        }
        ?.distinct()
        ?.sortedByDescending { it.length }
        ?: emptyList()

/**
 * Puente entre la API (Retrofit) y la Vista. Los ViewModels solo hablan con esto.
 *
 * Dataset i7cb-raxc (CUM Vigentes, INVIMA) para búsqueda y detalle. El precio
 * regulado (nauz-qkjw) y el catálogo de venta libre (xzwx-qpja) son datos
 * complementarios: si fallan, se muestra "sin dato" pero la pantalla sigue
 * funcionando. Nunca se tragamos una [CancellationException]: la cancelación
 * estructurada debe llegar hasta la corrutina que la originó.
 */
class MedicamentosRepositoryImpl(
    private val api: MedicamentosApi = RetrofitClient.api,
    private val normalizador: NormalizadorConsulta = NormalizadorHeuristico,
    private val enriquecedor: EnriquecedorFicha = EnriquecedorFichaVacio,
    private val buscadorImagenes: BuscadorImagenes = BuscadorImagenesVacio
) : MedicamentosRepository {

    /** Una sola carga del catálogo de venta libre por proceso, sin peticiones N+1. */
    private val catalogoMutex = Mutex()
    private var principiosVentaLibre: Set<String>? = null

    override suspend fun buscar(texto: String, contexto: String): List<Medicamento> =
        coroutineScope {
            val consulta = texto.trim()
            val contextoOCR = contexto.trim()
                .takeIf { it.isNotBlank() && it != consulta }
            val pista = contextoOCR ?: consulta

            // El catálogo de venta libre no depende de la búsqueda: se carga desde
            // el principio para no sumar su latencia al resultado.
            val catalogoDiferido = async { catalogoVentaLibre() }

            // Cuando el escáner entrega el OCR completo, probamos primero los términos
            // limpios. Si el visor eligió "INCE" pero la caja decía "ASPIRINA", Gemini
            // (o el normalizador heurístico) puede recuperar el nombre real. En una
            // búsqueda escrita a mano no hay contexto extra y no se hace este paso.
            if (contextoOCR != null) {
                val porContexto = buscarPorCandidatos(
                    normalizador.candidatos(contextoOCR),
                    pista
                )
                if (porContexto.isNotEmpty()) {
                    return@coroutineScope conVentaLibre(porContexto, catalogoDiferido)
                }
            }

            val encontrados = api.buscar(texto = consulta)
            // El texto venía del OCR y puede tener ruido. Antes de rendirnos, probamos
            // las palabras candidatas como prefijo del nombre comercial.
            val medicamentos = if (encontrados.isNotEmpty()) {
                // La API no ordena por parecido: sin esto, "ASPIRINA 100 MG" aparece
                // detrás de "CARDIOASPIRINA 81MG" y "ASPIRINA 500MG".
                SimilitudMedicamento.ordenar(aMedicamentos(encontrados), pista, consulta)
            } else {
                // Solo aquí (cuando $q falló) se permite el costo de Gemini.
                buscarPorCandidatos(normalizador.candidatos(pista), pista)
            }
            conVentaLibre(medicamentos, catalogoDiferido)
        }

    /** Completa la insignia de venta libre sin lanzar peticiones por tarjeta. */
    private suspend fun conVentaLibre(
        medicamentos: List<Medicamento>,
        catalogoDiferido: Deferred<Set<String>?>
    ): List<Medicamento> {
        val catalogo = catalogoDiferido.await() ?: return medicamentos
        return medicamentos.map { medicamento ->
            medicamento.copy(
                ventaLibre = medicamento.principiosActivos.firstOrNull().esVentaLibre(catalogo)
            )
        }
    }

    /**
     * Prueba `upper(producto) like 'PALABRA%'` hasta encontrar resultados y
     * devuelve esos resultados ordenados por parecido con el texto escaneado.
     */
    private suspend fun buscarPorCandidatos(
        candidatos: List<String>,
        pista: String
    ): List<Medicamento> {
        for (candidato in candidatos.take(MAX_CANDIDATOS)) {
            val where = "upper(producto) like '${candidato.replace("'", "''")}%'"
            val encontrados = aMedicamentos(api.buscarPorNombre(where = where))
            if (encontrados.isNotEmpty()) {
                return SimilitudMedicamento.ordenar(encontrados, pista, candidato)
            }
        }
        return emptyList()
    }

    /**
     * Sugerencias para el autocompletado. Primero intenta el prefijo completo que
     * escribió el usuario (rápido, preciso). Si no hay nada y el texto ya tiene
     * largo suficiente, reintenta solo con las primeras [PREFIJO_TOLERANTE] letras
     * y ordena por distancia de edición: así "acetaminfeno" (typo a mitad de
     * palabra) encuentra "ACETAMINOFEN". Un error en las primeras letras no se
     * recupera: sin eso, el `$where like` no tiene por dónde empezar.
     */
    override suspend fun sugerir(texto: String): List<Sugerencia> {
        val normalizado = normalizarTexto(texto) ?: return emptyList()
        if (normalizado.length < MIN_LARGO_SUGERENCIA) return emptyList()

        val porPrefijoCompleto = sugerirPorPrefijo(normalizado)
        val dtos = when {
            porPrefijoCompleto.isNotEmpty() -> porPrefijoCompleto
            normalizado.length > PREFIJO_TOLERANTE -> sugerirPorPrefijo(normalizado.take(PREFIJO_TOLERANTE))
            else -> emptyList()
        }

        return aMedicamentos(dtos)
            .map { Sugerencia(it.expediente, it.nombre, it.principiosActivos.firstOrNull()) }
            .distinctBy { it.expediente }
            .sortedBy { sugerencia ->
                val distNombre = distanciaEdicion(normalizado, normalizarTexto(sugerencia.nombre).orEmpty())
                val distActivo = sugerencia.principioActivo
                    ?.let { distanciaEdicion(normalizado, normalizarTexto(it).orEmpty()) }
                    ?: Int.MAX_VALUE
                minOf(distNombre, distActivo)
            }
            .take(MAX_SUGERENCIAS)
    }

    private suspend fun sugerirPorPrefijo(prefijo: String): List<MedicamentoDto> {
        val escapado = prefijo.replace("'", "''")
        val where = "(upper(producto) like '$escapado%') OR (upper(principioactivo) like '$escapado%')"
        return try {
            api.buscarPorNombre(where = where, select = SELECT_SUGERENCIA, limit = LIMITE_SUGERENCIA)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    override suspend fun cargarDetalle(expediente: String): Medicamento? {
        val id = expediente.trim()
        require(id.isNotEmpty() && id.all { it.isDigit() }) { "Expediente no válido: $expediente" }

        val base = api.detalle(id).firstOrNull()?.toMedicamentoBasico() ?: return null

        return coroutineScope {
            // El detalle va primero (de él salen el expediente y el principio activo),
            // pero precio, venta libre y enriquecimiento son independientes: en paralelo.
            val precioDiferido = async { precioMaximo(id) }
            val ventaLibreDiferido = async { esVentaLibre(base.principiosActivos.firstOrNull()) }
            // Se atrapa aquí, dentro de la corrutina hija: si se dejara escapar,
            // la excepción llegaría al scope y tumbaría también precio/venta libre.
            val fichaDiferida = async {
                try {
                    enriquecedor.enriquecer(base)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    FichaEnriquecida() // La ficha sigue funcionando sin IA.
                }
            }
            // Búsqueda de imagen real, independiente de lo que "proponga" Gemini
            // (que puede alucinar una URL que no existe): si Google Custom Search
            // no está configurado o no encuentra nada, se cae a lo que haya
            // sugerido la ficha enriquecida.
            val imagenesDiferidas = async {
                try {
                    buscadorImagenes.buscar(base)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    emptyList()
                }
            }

            val ficha = fichaDiferida.await()
            val imagenesReales = imagenesDiferidas.await()

            base.copy(
                precioMaximo = precioDiferido.await(),
                ventaLibre = ventaLibreDiferido.await(),
                paraQueSirve = ficha.paraQueSirve ?: base.paraQueSirve,
                paraQueSirveIA = ficha.paraQueSirve != null,
                comoTomar = ficha.comoTomar ?: base.comoTomar,
                comoTomarIA = ficha.comoTomar != null,
                frecuencia = ficha.frecuencia ?: base.frecuencia,
                imagenes = imagenesReales.ifEmpty { ficha.imagenes }
            )
        }
    }

    private suspend fun precioMaximo(expediente: String): String? = try {
        // El expediente ya está validado como numérico; duplicar la comilla es defensa
        // en profundidad por si algún día cambia el formato del dataset.
        val where = "starts_with(cum, '${expediente.replace("'", "''")}-')"
        api.precio(where = where)
            .firstOrNull()?.precioMaximo
            ?.trim()?.takeUnless { it.isBlank() }?.let { "$ $it" }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null // Sin precio es un resultado válido, no un error.
    }

    private suspend fun esVentaLibre(principioActivo: String?): Boolean {
        val principio = normalizar(principioActivo) ?: return false
        val catalogo = catalogoVentaLibre() ?: return false
        return principio in catalogo
    }

    /** Devuelve null solo si el catálogo opcional no se pudo cargar. */
    private suspend fun catalogoVentaLibre(): Set<String>? = try {
        catalogoMutex.withLock {
            principiosVentaLibre ?: api.ventaLibrePrincipios()
                .mapNotNull { fila -> normalizar(fila["principioactivo"] as? String) }
                .toSet()
                .also { principiosVentaLibre = it }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /**
     * Los dos datasets difieren en tildes y espacios: "ACETAMINOFEN" (CUM) frente
     * a "Acetaminofén" (venta libre). Normalizamos acentos, mayúsculas y espacios.
     */
    private fun normalizar(texto: String?): String? = normalizarTexto(texto)

    private fun String?.esVentaLibre(catalogo: Set<String>): Boolean =
        normalizar(this)?.let { it in catalogo } ?: false

    /**
     * Sustituye al `$group` de la API (que tarda ~4 s). Dos filas del mismo
     * expediente/products con distinto principio activo se agrupan en un solo
     * medicamento, conservando todos sus principios activos.
     */
    private fun aMedicamentos(dtos: List<MedicamentoDto>): List<Medicamento> {
        val agrupados = LinkedHashMap<String, Medicamento>()
        for (dto in dtos) {
            val basico = dto.toMedicamentoBasico()
            val clave = listOf(
                basico.expediente,
                normalizar(basico.nombre).orEmpty(),
                normalizar(basico.formaFarmaceutica).orEmpty()
            ).joinToString("|")
            val existente = agrupados[clave]
            agrupados[clave] = if (existente == null) {
                basico
            } else {
                val activos = (existente.principiosActivos + basico.principiosActivos)
                    .distinctBy { normalizar(it).orEmpty() }
                existente.copy(principiosActivos = activos)
            }
        }
        return agrupados.values.toList()
    }

    private fun MedicamentoDto.toMedicamentoBasico(): Medicamento {
        val nombre = producto?.trim().orEmpty().ifBlank { "Medicamento sin nombre" }
        return Medicamento(
            expediente = expediente.orEmpty(),
            nombre = nombre,
            laboratorio = titular?.trim().orEmpty().ifBlank { "No especificado" },
            formaFarmaceutica = formafarmaceutica?.trim().orEmpty().ifBlank { "No especificado" },
            vigente = estadoregistro?.trim().equals("Vigente", ignoreCase = true),
            // Se completa en buscar()/cargarDetalle() con el catálogo de venta libre.
            ventaLibre = false,
            paraQueSirve = descripcionatc?.trim().orEmpty().ifBlank { "No especificado" },
            principiosActivos = principioactivo?.let { listOf(it) } ?: emptyList(),
            registroInvima = registrosanitario?.trim().orEmpty().ifBlank { "No disponible" },
            precioMaximo = null // Solo se consulta en el Detalle.
        )
    }
}
