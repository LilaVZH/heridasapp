package com.heridasapp.mobile

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.Alignment
import com.heridasapp.mobile.ui.theme.*

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.io.IOException
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

private enum class FormularioAdmin { INSTITUCION_NUEVA, INSTITUCION_PROPIA, CUENTA }

private fun camposInstitucion(actual: JSONObject?) = listOf(
    ("nombre" to "Institución") to 150,
    ("identificacion" to "NIT o identificación") to 50,
    ("direccion" to "Dirección") to 200,
    ("telefono" to "Teléfono") to 35,
    ("correo" to "Correo institucional") to 254,
).map { (campo, maximo) ->
    val (clave, etiqueta) = campo
    CampoFormulario(clave, etiqueta, actual?.textoOpcional(clave).orEmpty(), maximo, clave == "nombre")
}

@Composable
internal fun PantallaAdministracion(
    sesion: Sesion,
    onSalir: () -> Unit,
    onSesionVencida: () -> Unit,
) {
    val sistema = sesion.rol == "admin_sistema"
    val rutaCuentas = if (sistema) "/api/v1/admin/administradores" else "/api/v1/admin/personal"
    var instituciones by remember(sesion.token) { mutableStateOf(emptyList<JSONObject>()) }
    var cuentas by remember(sesion.token) { mutableStateOf(emptyList<JSONObject>()) }
    var auditoria by remember(sesion.token) { mutableStateOf(emptyList<JSONObject>()) }
    var mostrarAuditoria by remember { mutableStateOf(false) }
    var busqueda by remember(sesion.token) { mutableStateOf("") }
    var formulario by remember { mutableStateOf<FormularioAdmin?>(null) }
    var institucionElegida by remember { mutableStateOf<JSONObject?>(null) }
    var confirmar by remember { mutableStateOf<JSONObject?>(null) }
    var actualizando by remember { mutableStateOf(false) }
    var revision by remember { mutableStateOf(0) }
    var cargando by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val tareas = rememberCoroutineScope()

    LaunchedEffect(sesion.token, revision, mostrarAuditoria) {
        cargando = true
        error = null
        try {
            instituciones = if (sistema) {
                JSONArray(consultarApi("/api/v1/admin/instituciones", sesion.token)).objetos()
            } else {
                listOf(JSONObject(consultarApi("/api/v1/admin/mi-institucion", sesion.token)))
            }
            cuentas = JSONArray(consultarApi(rutaCuentas, sesion.token)).objetos()
            if (mostrarAuditoria) {
                auditoria = JSONArray(consultarApi("/api/v1/admin/auditoria", sesion.token)).objetos()
            }
        } catch (_: SesionNoValida) {
            onSesionVencida()
        } catch (e: IOException) {
            error = e.message ?: "No se pudo cargar la administración."
        } catch (_: JSONException) {
            error = "El servidor devolvió un formato inesperado."
        } finally {
            cargando = false
        }
    }

    val operacion = formulario
    if (operacion != null) {
        val cuenta = operacion == FormularioAdmin.CUENTA
        val nueva = operacion == FormularioAdmin.INSTITUCION_NUEVA
        val camposCuenta = listOf(
            CampoFormulario("nombre", "Nombre completo", requerido = true),
            CampoFormulario("correo", "Correo personal", maximo = 254, requerido = true),
            CampoFormulario("contrasena", "Contraseña (mínimo 12 caracteres)",
                maximo = 128, requerido = true, secreto = true),
        )
        val campos = when {
            cuenta && !sistema -> camposCuenta + CampoFormulario(
                "rol", "Rol", "medico", requerido = true,
                opciones = listOf("medico" to "Medicina", "enfermero" to "Enfermería"),
            )
            cuenta -> camposCuenta
            else -> camposInstitucion(if (nueva) null else instituciones.firstOrNull())
        }
        val titulo = when (operacion) {
            FormularioAdmin.INSTITUCION_NUEVA -> "Nueva institución"
            FormularioAdmin.INSTITUCION_PROPIA -> "Editar institución"
            FormularioAdmin.CUENTA -> if (sistema) "Nuevo administrador institucional" else "Nuevo profesional"
        }
        Formulario(
            titulo = titulo,
            campos = campos,
            onVolver = { formulario = null },
            onGuardado = { formulario = null; revision++ },
            onSesionVencida = onSesionVencida,
        ) { datos ->
            val cuerpo = JSONObject()
            datos.forEach { (clave, valor) ->
                cuerpo.put(clave, if (clave == "contrasena") valor else valor.trim())
            }
            if (cuenta) {
                require(datos.getValue("contrasena").length >= 12) {
                    "La contraseña debe tener al menos 12 caracteres."
                }
                if (sistema) {
                    val id = requireNotNull(institucionElegida?.getInt("id")) {
                        "Selecciona una institución."
                    }
                    cuerpo.put("institucion_id", id)
                } else {
                    val rol = datos.getValue("rol").trim().lowercase().replace("é", "e")
                    require(rol == "medico" || rol == "enfermero") { "Escribe medico o enfermero." }
                    cuerpo.put("rol", rol)
                }
                consultarApi(rutaCuentas, sesion.token, "POST", cuerpo)
            } else {
                val ruta = if (nueva) "/api/v1/admin/instituciones" else "/api/v1/admin/mi-institucion"
                consultarApi(ruta, sesion.token, if (nueva) "POST" else "PUT", cuerpo)
            }
        }
        return
    }

    val cuentaElegida = confirmar
    if (cuentaElegida != null) {
        val activar = cuentaElegida.optInt("activo") == 0
        val accion = if (activar) "Habilitar" else "Deshabilitar"
        AlertDialog(
            onDismissRequest = { confirmar = null },
            title = { Text("$accion cuenta") },
            text = { Text(cuentaElegida.getString("correo")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmar = null
                    actualizando = true
                    error = null
                    tareas.launch {
                        try {
                            val id = cuentaElegida.getInt("id")
                            consultarApi("$rutaCuentas/$id/estado", sesion.token, "PUT",
                                JSONObject().put("activo", activar))
                            revision++
                        } catch (_: SesionNoValida) {
                            onSesionVencida()
                        } catch (e: IOException) {
                            error = e.message ?: "No se pudo cambiar el estado."
                        } finally {
                            actualizando = false
                        }
                    }
                }) { Text(accion) }
            },
            dismissButton = { TextButton(onClick = { confirmar = null }) { Text("Cancelar") } },
        )
    }

    val filtro = busqueda.trim()
    val cuentasVisibles = cuentas.filter {
        it.getString("nombre").contains(filtro, ignoreCase = true) ||
            it.getString("correo").contains(filtro, ignoreCase = true)
    }
    Scaffold(
        topBar = { CabeceraMarca { TextButton(onClick = onSalir) { Text("Cerrar sesión") } } },
    ) { espacio ->
        LazyColumn(
            Modifier.fillMaxSize().padding(espacio).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text("Gestión institucional", style = MaterialTheme.typography.headlineMedium)
                Text(sesion.nombre, color = Pizarra)
            }
            if (cargando) item { Text("Cargando…") }
            error?.let { mensaje ->
                item {
                    Text(mensaje, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { revision++ }) { Text("Reintentar") }
                }
            }
            if (!cargando) {
                item {
                    Text(if (sistema) "Instituciones" else "Mi institución",
                        style = MaterialTheme.typography.titleLarge)
                    Button(onClick = {
                        formulario = if (sistema) FormularioAdmin.INSTITUCION_NUEVA
                            else FormularioAdmin.INSTITUCION_PROPIA
                    }, enabled = !actualizando && (sistema || instituciones.isNotEmpty())) {
                        Text(if (sistema) "Nueva institución" else "Editar datos")
                    }
                }
                items(instituciones, key = { "institucion-" + it.getInt("id") }) { institucion ->
                    PanelClinico {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Azulejo(Simbolo.Hospital)
                            Text(institucion.getString("nombre"), style = MaterialTheme.typography.titleMedium)
                        }
                            listOf("identificacion", "direccion", "telefono", "correo").forEach {
                                val dato = institucion.textoOpcional(it)
                                if (dato.isNotBlank()) Text(dato, color = Pizarra)
                            }
                            if (sistema) {
                                TextButton(onClick = {
                                    institucionElegida = institucion
                                    formulario = FormularioAdmin.CUENTA
                                }, enabled = !actualizando && institucion.optInt("activa") == 1) {
                                    Text("Registrar administrador")
                                }
                            }
                    }
                }
                item {
                    Text(if (sistema) "Administradores" else "Personal de salud",
                        style = MaterialTheme.typography.titleLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Insignia("${cuentas.count { it.optInt("activo") == 1 }} activas", VerdeClaro, Verde)
                        Insignia("${cuentas.count { it.optInt("activo") != 1 }} deshabilitadas", Rosa, Coral)
                    }
                    if (!sistema) {
                        Button(onClick = { formulario = FormularioAdmin.CUENTA },
                            enabled = !actualizando && instituciones.isNotEmpty()) {
                            Text("Registrar profesional")
                        }
                    }
                    if (cuentas.isEmpty()) Text("Aún no hay cuentas registradas.")
                    else OutlinedTextField(
                        value = busqueda,
                        onValueChange = { busqueda = it },
                        label = { Text("Buscar nombre o correo") },
                        leadingIcon = { Icono(Simbolo.Buscar) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (cuentas.isNotEmpty() && cuentasVisibles.isEmpty()) {
                        Text("Ninguna cuenta coincide con la búsqueda.", color = Pizarra)
                    }
                }
                items(cuentasVisibles, key = { "cuenta-" + it.getInt("id") }) { cuenta ->
                    val activa = cuenta.optInt("activo") == 1
                    val institucion = instituciones.find {
                        it.getInt("id") == cuenta.optInt("institucion_id")
                    }
                    PanelClinico {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Azulejo(Simbolo.Persona)
                            Column(Modifier.weight(1f)) {
                                Text(cuenta.getString("nombre"), style = MaterialTheme.typography.titleMedium)
                                Text(cuenta.getString("correo"), color = Pizarra,
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                            if (sistema && institucion != null) Text(institucion.getString("nombre"))
                            Text(when (cuenta.optString("rol")) {
                                "medico" -> "Medicina"
                                "enfermero" -> "Enfermería"
                                else -> "Administración institucional"
                            })
                            Insignia(if (activa) "Activa" else "Deshabilitada",
                                if (activa) VerdeClaro else Rosa, if (activa) Verde else Coral)
                            TextButton(onClick = { confirmar = cuenta }, enabled = !actualizando) {
                                Text(if (activa) "Deshabilitar" else "Habilitar")
                            }
                    }
                }
            }
            item {
                TextButton(onClick = { mostrarAuditoria = !mostrarAuditoria }, enabled = !cargando) {
                    Text(if (mostrarAuditoria) "Ocultar actividad administrativa" else "Ver actividad administrativa")
                }
            }
            if (mostrarAuditoria && !cargando) {
                items(auditoria, key = { "evento-" + it.getInt("id") }) { evento ->
                    Text("${mostrarFechaColombia(evento.getString("fecha_creacion"))} · " +
                        evento.getString("accion").replace('_', ' ') +
                        " · Usuario #${evento.getInt("actor_id")}, registro #${evento.getInt("objeto_id")}")
                }
            }
        }
    }
}
