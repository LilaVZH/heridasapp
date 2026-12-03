package com.heridasapp.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import java.io.IOException
import kotlinx.coroutines.launch

internal data class CampoFormulario(
    val clave: String,
    val etiqueta: String,
    val valor: String = "",
    val maximo: Int = 150,
    val requerido: Boolean = false,
    val secreto: Boolean = false,
    val multilinea: Boolean = false,
    val opciones: List<Pair<String, String>> = emptyList(),
    val esFecha: Boolean = false,
)

@Composable
internal fun Formulario(
    titulo: String,
    campos: List<CampoFormulario>,
    onVolver: () -> Unit,
    onGuardado: () -> Unit,
    onSesionVencida: () -> Unit,
    contexto: String? = null,
    guardar: suspend (Map<String, String>) -> Unit,
) {
    var valores by remember {
        mutableStateOf(campos.associate { it.clave to it.valor })
    }
    var error by remember { mutableStateOf<String?>(null) }
    var guardando by remember { mutableStateOf(false) }
    val tareas = rememberCoroutineScope()
    BackHandler { if (!guardando) onVolver() }

    Scaffold(topBar = { CabeceraMarca() }) { espacio ->
        Column(
            Modifier.fillMaxSize().padding(espacio).imePadding()
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(titulo, style = MaterialTheme.typography.headlineMedium)
            contexto?.let {
                PanelClinico(fondo = com.heridasapp.mobile.ui.theme.AzulClaro) {
                    Text(it, style = MaterialTheme.typography.titleMedium)
                }
            }
            PanelClinico {
            campos.forEach { campo ->
                if (campo.esFecha) {
                    CampoCalendario(
                        etiqueta = campo.etiqueta,
                        valor = valores[campo.clave].orEmpty(),
                        requerido = campo.requerido,
                        habilitado = !guardando,
                        onCambio = { valores = valores + (campo.clave to it) },
                    )
                    return@forEach
                }
                if (campo.opciones.isNotEmpty()) {
                    Text(campo.etiqueta, style = MaterialTheme.typography.titleSmall)
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        campo.opciones.forEach { (valor, etiqueta) ->
                            FilterChip(
                                selected = valores[campo.clave] == valor,
                                onClick = { valores = valores + (campo.clave to valor) },
                                label = { Text(etiqueta) },
                                enabled = !guardando,
                            )
                        }
                    }
                    return@forEach
                }
                OutlinedTextField(
                    value = valores[campo.clave].orEmpty(),
                    onValueChange = {
                        if (it.length <= campo.maximo) valores = valores + (campo.clave to it)
                    },
                    label = { Text(campo.etiqueta) },
                    singleLine = !campo.multilinea,
                    enabled = !guardando,
                    visualTransformation = if (campo.secreto) PasswordVisualTransformation()
                        else VisualTransformation.None,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
            Button(
                modifier = Modifier.fillMaxWidth(),
                enabled = !guardando && campos.none {
                    it.requerido && valores[it.clave].isNullOrBlank()
                },
                onClick = {
                    guardando = true
                    error = null
                    tareas.launch {
                        try {
                            guardar(valores)
                            onGuardado()
                        } catch (_: SesionNoValida) {
                            onSesionVencida()
                        } catch (e: IOException) {
                            error = e.message ?: "No se pudo guardar."
                        } catch (e: IllegalArgumentException) {
                            error = e.message ?: "Revisa los datos."
                        } finally {
                            guardando = false
                        }
                    }
                },
            ) { Text(if (guardando) "Guardando…" else "Guardar") }
            TextButton(enabled = !guardando, onClick = onVolver) { Text("Cancelar") }
        }
    }
}
