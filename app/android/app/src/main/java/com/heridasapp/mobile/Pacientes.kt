package com.heridasapp.mobile

import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.heridasapp.mobile.ui.theme.*

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeParseException
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal fun fechaFormulario(valor: String): String? {
    if (valor.isBlank()) return null
    return try {
        LocalDate.parse(valor.trim()).toString()
    } catch (_: DateTimeParseException) {
        throw IllegalArgumentException("Escribe la fecha en formato AAAA-MM-DD.")
    }
}

internal fun JSONArray.objetos(): List<JSONObject> = List(length()) { getJSONObject(it) }

@Composable
internal fun PantallaPacientes(sesion: Sesion, onSalir: () -> Unit, onSesionVencida: () -> Unit) {
    var pacientes by remember(sesion.token) { mutableStateOf(emptyList<JSONObject>()) }
    var seleccionadoId by remember(sesion.token) { mutableStateOf<Int?>(null) }
    var editando by remember(sesion.token) { mutableStateOf(false) }
    var creando by remember(sesion.token) { mutableStateOf(false) }
    var busqueda by remember(sesion.token) { mutableStateOf("") }
    var revision by remember(sesion.token) { mutableStateOf(0) }
    var cargando by remember(sesion.token) { mutableStateOf(true) }
    var error by remember(sesion.token) { mutableStateOf<String?>(null) }
    var enInicio by remember(sesion.token) { mutableStateOf(true) }
    val seleccionado = pacientes.find { it.getInt("id") == seleccionadoId }

    LaunchedEffect(sesion.token, revision) {
        cargando = true
        error = null
        try {
            pacientes = JSONArray(consultarApi("/api/v1/pacientes", sesion.token)).objetos()
        } catch (_: SesionNoValida) {
            onSesionVencida()
        } catch (e: IOException) {
            error = e.message ?: "No se pudo consultar pacientes."
        } catch (_: JSONException) {
            error = "El servidor devolvió un formato inesperado."
        } finally {
            cargando = false
        }
    }

    if (creando || (editando && seleccionado != null)) {
        val actual = if (creando) null else seleccionado
        val campos = listOf(
            CampoFormulario("nombre", "Nombre completo", actual?.textoOpcional("nombre").orEmpty(), 150, true),
            CampoFormulario("documento", "Documento", actual?.textoOpcional("documento").orEmpty(), 40),
            CampoFormulario("fecha_nacimiento", "Fecha de nacimiento",
                actual?.textoOpcional("fecha_nacimiento").orEmpty(), esFecha = true),
            CampoFormulario("genero", "Género", actual?.textoOpcional("genero").orEmpty(), 40),
            CampoFormulario("telefono", "Teléfono", actual?.textoOpcional("telefono").orEmpty(), 35),
        )
        Formulario(
            titulo = if (actual == null) "Nuevo paciente" else "Editar paciente",
            contexto = actual?.textoOpcional("codigo")?.takeIf { it.isNotBlank() },
            campos = campos,
            onVolver = { creando = false; editando = false },
            onGuardado = { creando = false; editando = false; enInicio = false; revision++ },
            onSesionVencida = onSesionVencida,
        ) { datos ->
            val cuerpo = JSONObject()
            datos.forEach { (clave, valor) ->
                val limpio = if (clave == "fecha_nacimiento") fechaFormulario(valor)
                    else valor.trim().takeIf { it.isNotEmpty() }
                cuerpo.put(clave, limpio ?: JSONObject.NULL)
            }
            val ruta = if (actual == null) "/api/v1/pacientes"
                else "/api/v1/pacientes/${actual.getInt("id")}"
            consultarApi(ruta, sesion.token, if (actual == null) "POST" else "PUT", cuerpo)
        }
        return
    }

    if (seleccionado != null) {
        PantallaHeridas(
            pacienteId = seleccionado.getInt("id"),
            pacienteCodigo = seleccionado.getString("codigo"),
            token = sesion.token,
            onVolver = { seleccionadoId = null },
            onSesionVencida = onSesionVencida,
            paciente = seleccionado,
            onEditarPaciente = { editando = true },
        )
        return
    }

    val filtro = busqueda.trim()
    val visibles = pacientes.filter { paciente ->
        listOf("codigo", "nombre", "documento").any {
            paciente.textoOpcional(it).contains(filtro, ignoreCase = true)
        }
    }
    BackHandler(enabled = !enInicio) { enInicio = true }
    Scaffold(
        topBar = { CabeceraMarca { TextButton(onClick = onSalir) { Text("Cerrar sesión") } } },
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                val colores = NavigationBarItemDefaults.colors(indicatorColor = Rosa, selectedIconColor = Coral)
                NavigationBarItem(enInicio, { enInicio = true },
                    icon = { Icono(Simbolo.Inicio, if (enInicio) Coral else Azul) },
                    label = { Text("Inicio") }, colors = colores)
                NavigationBarItem(!enInicio, { enInicio = false },
                    icon = { Icono(Simbolo.Persona, if (!enInicio) Coral else Azul) },
                    label = { Text("Pacientes") }, colors = colores)
            }
        },
    ) { espacio ->
        if (enInicio) {
            LazyColumn(
                Modifier.fillMaxSize().padding(espacio).padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 18.dp),
            ) {
                item {
                    Text("Hola, ${sesion.nombre}", style = MaterialTheme.typography.headlineLarge)
                }
                item {
                    PanelClinico(fondo = Rosa) {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Azulejo(Simbolo.Persona, Color.White, Coral)
                            Column {
                                Text("Personal de salud", style = MaterialTheme.typography.titleMedium)
                                Text(if (sesion.rol == "medico") "Medicina" else "Enfermería", color = Pizarra)
                            }
                        }
                    }
                }
                item { Text("Accesos rápidos", style = MaterialTheme.typography.titleLarge) }
                item {
                    FilaClinica("Pacientes", "Buscar pacientes y consultar sus heridas", Simbolo.Persona,
                        { enInicio = false })
                }
                item {
                    FilaClinica("Nuevo paciente", "Registrar un perfil en tu institución", Simbolo.Mas,
                        { creando = true }, Rosa, Coral)
                }
            }
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(espacio).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text("Pacientes", modifier = Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                Button(onClick = { creando = true }) { Text("+ Nuevo paciente") }
            }
            OutlinedTextField(
                value = busqueda,
                onValueChange = { busqueda = it },
                label = { Text("Buscar paciente") },
                placeholder = { Text("Nombre, documento o código") },
                leadingIcon = { Icono(Simbolo.Buscar) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            when {
                cargando -> Text("Cargando pacientes…")
                error != null -> {
                    Text(error.orEmpty())
                    Button(onClick = { revision++ }) { Text("Reintentar") }
                }
                visibles.isEmpty() -> Text(
                    if (filtro.isEmpty()) "Todavía no hay pacientes registrados."
                    else "No hay pacientes que coincidan con la búsqueda."
                )
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(visibles, key = { it.getInt("id") }) { paciente ->
                        FilaClinica(
                            titulo = paciente.textoOpcional("nombre").ifBlank { paciente.getString("codigo") },
                            subtitulo = listOf(paciente.getString("codigo"), paciente.textoOpcional("documento"))
                                .filter { it.isNotBlank() }.joinToString(" · "),
                            simbolo = Simbolo.Persona,
                            onClick = { seleccionadoId = paciente.getInt("id") },
                        )
                    }
                }
            }
        }
    }
}
