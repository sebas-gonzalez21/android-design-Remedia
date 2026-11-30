package com.example.remedia.data.dto

/** Cuerpo del POST a Serper (`/images`): búsqueda de Google Imágenes, en Colombia y en español. */
data class SerperImagenesPeticion(
    val q: String,
    val gl: String = "co",
    val hl: String = "es",
    val num: Int = 10
)

/** Respuesta de Serper: solo nos interesa la URL de cada imagen. */
data class SerperImagenesRespuesta(
    val images: List<SerperImagen>? = null
)

data class SerperImagen(
    val imageUrl: String? = null
)
