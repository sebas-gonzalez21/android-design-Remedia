package com.example.remedia

import com.example.remedia.data.repository.BuscadorImagenesGoogle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuscadorImagenesGoogleTest {

    private val api = FakeGoogleImageSearchApi()

    @Test
    fun `sin key o cx no llama a la api`() = runTest {
        val buscador = BuscadorImagenesGoogle(api, key = "", cx = "cx123")

        val resultado = buscador.buscar(medicamentoDePrueba())

        assertTrue(resultado.isEmpty())
        assertEquals(null, api.ultimaConsulta)
    }

    @Test
    fun `arma la consulta con nombre y laboratorio y filtra solo https`() = runTest {
        api.responder("https://ejemplo.com/foto.png", "http://inseguro.com/foto.png")

        val buscador = BuscadorImagenesGoogle(api, key = "k", cx = "cx123")
        val resultado = buscador.buscar(medicamentoDePrueba(nombre = "DOLEX"))

        assertEquals(listOf("https://ejemplo.com/foto.png"), resultado)
        assertTrue(api.ultimaConsulta!!.contains("DOLEX"))
        assertTrue(api.ultimaConsulta!!.contains("HALEON"))
    }

    @Test
    fun `si la api falla no rompe, devuelve lista vacia`() = runTest {
        api.handler = { throw RuntimeException("sin red") }

        val buscador = BuscadorImagenesGoogle(api, key = "k", cx = "cx123")
        val resultado = buscador.buscar(medicamentoDePrueba())

        assertTrue(resultado.isEmpty())
    }
}
