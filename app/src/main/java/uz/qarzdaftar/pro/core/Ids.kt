package uz.qarzdaftar.pro.core

import java.util.UUID

/** Idempotentlik kaliti: bir operatsiya ikki marta saqlanmasligi uchun. */
fun newRequestId(): String = UUID.randomUUID().toString()
