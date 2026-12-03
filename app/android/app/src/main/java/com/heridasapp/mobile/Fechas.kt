package com.heridasapp.mobile

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

private val formatoServidor = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
private val formatoColombia = DateTimeFormatter.ofPattern(
    "dd/MM/uuuu · h:mm a",
    Locale.forLanguageTag("es-CO"),
)
private val zonaColombia = ZoneId.of("America/Bogota")

internal fun mostrarFechaColombia(fechaUtc: String): String =
    try {
        LocalDateTime.parse(fechaUtc, formatoServidor)
            .atOffset(ZoneOffset.UTC)
            .atZoneSameInstant(zonaColombia)
            .format(formatoColombia)
    } catch (_: DateTimeParseException) {
        "Fecha no disponible"
    }