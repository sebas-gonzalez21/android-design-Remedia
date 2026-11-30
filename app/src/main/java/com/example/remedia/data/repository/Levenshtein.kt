package com.example.remedia.data.repository

/**
 * Distancia de edición clásica (inserciones, borrados, sustituciones). Se usa
 * para tolerar errores de tipeo en el autocompletado: si el usuario escribió
 * "acetaminfeno", esto permite reconocerlo como cercano a "ACETAMINOFEN".
 */
internal fun distanciaEdicion(a: String, b: String): Int {
    if (a == b) return 0
    if (a.isEmpty()) return b.length
    if (b.isEmpty()) return a.length

    var fila = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val nueva = IntArray(b.length + 1)
        nueva[0] = i
        for (j in 1..b.length) {
            nueva[j] = if (a[i - 1] == b[j - 1]) {
                fila[j - 1]
            } else {
                1 + minOf(fila[j - 1], fila[j], nueva[j - 1])
            }
        }
        fila = nueva
    }
    return fila[b.length]
}
