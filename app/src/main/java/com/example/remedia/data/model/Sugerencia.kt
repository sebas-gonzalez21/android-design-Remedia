package com.example.remedia.data.model

/** Resultado liviano para el autocompletado: solo lo necesario para listar y navegar. */
data class Sugerencia(
    val expediente: String,
    val nombre: String,
    val principioActivo: String?
)
