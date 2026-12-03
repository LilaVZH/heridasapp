package com.heridasapp.mobile

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

private val formatoFecha = DateTimeFormatter.ofPattern("dd/MM/uuuu")

internal fun hoyCalendario(): LocalDate = LocalDate.now(ZoneId.of("America/Bogota"))

private fun leerFechaIso(valor: String): LocalDate? = try {
    LocalDate.parse(valor)
} catch (_: DateTimeParseException) {
    null
}

internal fun mostrarFechaCalendario(valor: String): String =
    leerFechaIso(valor)?.format(formatoFecha) ?: valor

private fun LocalDate.milisegundosUtc(): Long =
    atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CampoCalendario(
    etiqueta: String,
    valor: String,
    requerido: Boolean,
    habilitado: Boolean,
    onCambio: (String) -> Unit,
) {
    var abierto by remember { mutableStateOf(false) }
    Text(etiqueta, style = MaterialTheme.typography.titleSmall)
    OutlinedButton(
        onClick = { abierto = true },
        enabled = habilitado,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icono(Simbolo.Calendario)
            Text(if (valor.isBlank()) "Elegir fecha" else mostrarFechaCalendario(valor))
        }
    }
    if (!requerido && valor.isNotBlank()) {
        TextButton(onClick = { onCambio("") }, enabled = habilitado) {
            Text("Quitar fecha")
        }
    }

    if (abierto) {
        val hoy = hoyCalendario()
        val fecha = leerFechaIso(valor)?.takeUnless { it.isAfter(hoy) }
        val limite = hoy.milisegundosUtc()
        val fechasPermitidas = remember(limite) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    utcTimeMillis <= limite
            }
        }
        val calendario = rememberDatePickerState(
            initialSelectedDateMillis = fecha?.milisegundosUtc(),
            initialDisplayedMonthMillis = (fecha ?: hoy).milisegundosUtc(),
            yearRange = minOf(1900, fecha?.year ?: 1900)..hoy.year,
            selectableDates = fechasPermitidas,
        )

        DatePickerDialog(
            onDismissRequest = { abierto = false },
            confirmButton = {
                TextButton(
                    enabled = calendario.selectedDateMillis != null,
                    onClick = {
                        calendario.selectedDateMillis?.let {
                            val seleccionada = Instant.ofEpochMilli(it)
                                .atOffset(ZoneOffset.UTC).toLocalDate()
                            onCambio(seleccionada.toString())
                        }
                        abierto = false
                    },
                ) { Text("Aceptar") }
            },
            dismissButton = {
                TextButton(onClick = { abierto = false }) { Text("Cancelar") }
            },
        ) {
            DatePicker(state = calendario, showModeToggle = false)
        }
    }
}
