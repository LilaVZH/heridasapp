package com.heridasapp.mobile

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

private const val ALIAS = "heridasapp-sesion-v1"
private const val CIFRADO = "AES/GCM/NoPadding"

internal fun Sesion.milisegundosRestantes(): Long = runCatching {
    val cuerpo = Base64.decode(token.split('.')[1], Base64.URL_SAFE or Base64.NO_WRAP)
    val expira = JSONObject(cuerpo.toString(Charsets.UTF_8)).getLong("exp")
    (expira * 1000L - System.currentTimeMillis()).coerceAtLeast(0L)
}.getOrDefault(0L)

internal class AlmacenSesion(contexto: Context) {
    private val datos = contexto.getSharedPreferences("heridasapp_sesion", Context.MODE_PRIVATE)

    private fun clave(crear: Boolean): SecretKey? {
        val llaves = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (llaves.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        if (!crear) return null
        val generador = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generador.init(
            KeyGenParameterSpec.Builder(
                ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return generador.generateKey()
    }

    fun guardar(sesion: Sesion) {
        runCatching {
            val secreto = requireNotNull(clave(crear = true))
            val cifrador = Cipher.getInstance(CIFRADO)
            cifrador.init(Cipher.ENCRYPT_MODE, secreto)
            val contenido = JSONObject().put("token", sesion.token)
                .put("nombre", sesion.nombre).put("rol", sesion.rol)
                .toString().toByteArray(Charsets.UTF_8)
            datos.edit()
                .putString("iv", Base64.encodeToString(cifrador.iv, Base64.NO_WRAP))
                .putString("sesion", Base64.encodeToString(cifrador.doFinal(contenido), Base64.NO_WRAP))
                .apply()
        }.onFailure { borrar() }
    }

    fun leer(): Sesion? {
        val cifrado = datos.getString("sesion", null) ?: return null
        val sesion = runCatching {
            val iv = Base64.decode(datos.getString("iv", "").orEmpty(), Base64.NO_WRAP)
            val secreto = requireNotNull(clave(crear = false))
            val cifrador = Cipher.getInstance(CIFRADO)
            cifrador.init(Cipher.DECRYPT_MODE, secreto, GCMParameterSpec(128, iv))
            val contenido = JSONObject(
                cifrador.doFinal(Base64.decode(cifrado, Base64.NO_WRAP)).toString(Charsets.UTF_8)
            )
            Sesion(contenido.getString("token"), contenido.getString("nombre"), contenido.getString("rol"))
                .takeIf { it.milisegundosRestantes() > 0 }
        }.getOrNull()
        if (sesion == null) borrar()
        return sesion
    }

    fun borrar() {
        datos.edit().remove("iv").remove("sesion").apply()
    }
}
