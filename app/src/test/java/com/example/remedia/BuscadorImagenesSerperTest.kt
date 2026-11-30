package com.example.remedia

import com.example.remedia.data.repository.BuscadorImagenesSerper
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuscadorImagenesSerperTest {

    private val api = FakeSerperImageSearchApi()

    @Test
    fun `sin key no llama a la api`() = runTest {
        val buscador = BuscadorImagenesSerper(api, key = "")

        val resultado = buscador.buscar(medicamentoDePrueba())

        assertTrue(resultado.isEmpty())
        assertEquals(null, api.ultimaConsulta)
    }

    @Test
    fun `manda la key, arma la consulta y filtra solo https`() = runTest {
        api.responder("https://ejemplo.com/foto.png", "http://inseguro.com/foto.png")

        val buscador = BuscadorImagenesSerper(api, key = "k")
        val resultado = buscador.buscar(medicamentoDePrueba(nombre = "DOLEX"))

        assertEquals(listOf("https://ejemplo.com/foto.png"), resultado)
        assertEquals("k", api.ultimaKey)
        assertTrue(api.ultimaConsulta!!.contains("DOLEX"))
        assertTrue(api.ultimaConsulta!!.contains("HALEON"))
    }

    @Test
    fun `si la api falla no rompe, devuelve lista vacia`() = runTest {
        api.handler = { throw RuntimeException("sin red") }

        val buscador = BuscadorImagenesSerper(api, key = "k")
        val resultado = buscador.buscar(medicamentoDePrueba())

        assertTrue(resultado.isEmpty())
    }
}
