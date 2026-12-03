package com.heridasapp.mobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.heridasapp.mobile.ui.theme.Pizarra
import androidx.compose.ui.unit.dp
import java.io.IOException
import kotlinx.coroutines.launch
import org.json.JSONException
import org.json.JSONObject

private suspend fun iniciarSesion(correo: String, contrasena: String): Sesion {
    val datos = JSONObject().put("correo", correo.trim()).put("contrasena", contrasena)
    val respuesta = JSONObject(consultarApi("/api/v1/auth/login", metodo = "POST", datos = datos))
    val usuario = respuesta.getJSONObject("usuario")
    return Sesion(respuesta.getString("access_token"), usuario.getString("nombre"), usuario.getString("rol"))
}

@Composable
internal fun PantallaIngreso(
    aviso: String?,
    onIngreso: (Sesion) -> Unit,
) {
    var correo by remember { mutableStateOf("") }
    var contrasena by remember { mutableStateOf("") }
    var enviando by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var mostrarContrasena by remember { mutableStateOf(false) }
    val tareas = rememberCoroutineScope()

    Scaffold { espacio ->
        Column(
            modifier = Modifier.fillMaxSize().padding(espacio).imePadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        ) {
            MarcaHeridas(grande = true)
            PanelClinico(modifier = Modifier.widthIn(max = 440.dp)) {
            Text("¡Bienvenido!", style = MaterialTheme.typography.headlineLarge)
            Text("Inicia sesión para gestionar pacientes y dar seguimiento a sus heridas.",
                color = Pizarra, style = MaterialTheme.typography.bodyMedium)

            OutlinedTextField(
                value = correo,
                onValueChange = { correo = it },
                label = { Text("Correo electrónico") },
                leadingIcon = { Icono(Simbolo.Persona) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                singleLine = true,
                enabled = !enviando,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = contrasena,
                onValueChange = { contrasena = it },
                label = { Text("Contraseña") },
                leadingIcon = { Icono(Simbolo.Candado) },
                trailingIcon = {
                    TextButton(onClick = { mostrarContrasena = !mostrarContrasena }) {
                        Text(if (mostrarContrasena) "Ocultar" else "Ver")
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true,
                enabled = !enviando,
                visualTransformation = if (mostrarContrasena) VisualTransformation.None else PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )

            (error ?: aviso)?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Button(
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                enabled = !enviando && correo.isNotBlank() && contrasena.isNotEmpty(),
                onClick = {
                    enviando = true
                    error = null
                    tareas.launch {
                        try {
                            val token = iniciarSesion(correo, contrasena)
                            contrasena = ""
                            onIngreso(token)
                        } catch (e: IOException) {
                            error = e.message ?: "No se pudo conectar con el servidor."
                        } catch (_: JSONException) {
                            error = "El servidor devolvió una respuesta inesperada."
                        } finally {
                            enviando = false
                        }
                    }
                },
            ) {
                Text(if (enviando) "Ingresando…" else "Ingresar")
            }
            }
        }
    }
}
