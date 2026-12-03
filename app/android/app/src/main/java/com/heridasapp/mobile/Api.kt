package com.heridasapp.mobile

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal class SesionNoValida : IOException()

internal fun urlApi(ruta: String): URL = URL(BuildConfig.API_BASE_URL + ruta)

internal suspend fun consultarApi(
    ruta: String,
    token: String? = null,
    metodo: String = "GET",
    datos: JSONObject? = null,
): String = withContext(Dispatchers.IO) {
    val conexion = urlApi(ruta).openConnection() as HttpURLConnection
    try {
        conexion.requestMethod = metodo
        conexion.instanceFollowRedirects = false
        conexion.connectTimeout = 5_000
        conexion.readTimeout = 15_000
        conexion.useCaches = false
        token?.let { conexion.setRequestProperty("Authorization", "Bearer $it") }
        if (datos != null) {
            conexion.doOutput = true
            conexion.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            val cuerpo = datos.toString().toByteArray(Charsets.UTF_8)
            conexion.setFixedLengthStreamingMode(cuerpo.size)
            conexion.outputStream.use { it.write(cuerpo) }
        }
        val codigo = conexion.responseCode
        if (codigo == 401 && token != null) throw SesionNoValida()
        if (codigo !in 200..299) {
            val cuerpo = conexion.errorStream?.bufferedReader()?.use { it.readText() }
            val mensaje = cuerpo?.let {
                runCatching {
                    val detalle = JSONObject(it).opt("detail")
                    detalle as? String
                }.getOrNull()
            }
            throw IOException(mensaje ?: if (codigo == 422) {
                "Revisa los datos del formulario."
            } else {
                "El servidor respondió con HTTP $codigo."
            })
        }
        conexion.inputStream.bufferedReader().use { it.readText() }
    } finally {
        conexion.disconnect()
    }
}

internal fun JSONObject.textoOpcional(clave: String): String =
    if (isNull(clave)) "" else optString(clave)
