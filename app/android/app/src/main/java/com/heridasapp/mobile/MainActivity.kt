package com.heridasapp.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.heridasapp.mobile.ui.theme.HeridasAppTheme
import kotlinx.coroutines.delay

internal data class Sesion(val token: String, val nombre: String, val rol: String)

class MainActivity : ComponentActivity() {
    private var revisionSesion by mutableStateOf(0)

    override fun onResume() {
        super.onResume()
        revisionSesion++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val almacenSesion = AlmacenSesion(applicationContext)
        setContent {
            HeridasAppTheme {
                var sesion by remember { mutableStateOf(almacenSesion.leer()) }
                var aviso by remember { mutableStateOf<String?>(null) }
                val actual = sesion
                val salir = {
                    almacenSesion.borrar()
                    sesion = null
                }
                val sesionVencida = {
                    aviso = "Tu sesión ya no es válida. Vuelve a ingresar."
                    salir()
                }
                LaunchedEffect(actual?.token, revisionSesion) {
                    if (actual != null) {
                        delay(actual.milisegundosRestantes())
                        sesionVencida()
                    }
                }

                when (actual?.rol) {
                    null -> PantallaIngreso(aviso = aviso) {
                        aviso = null
                        almacenSesion.guardar(it)
                        sesion = it
                    }
                    "medico", "enfermero" -> PantallaPacientes(actual, salir, sesionVencida)
                    else -> PantallaAdministracion(actual, salir, sesionVencida)
                }
            }
        }
    }
}
