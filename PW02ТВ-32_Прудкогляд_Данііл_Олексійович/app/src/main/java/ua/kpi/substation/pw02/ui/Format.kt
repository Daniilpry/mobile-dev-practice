package ua.kpi.substation.pw02.ui

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Число з одним знаком після коми. */
fun fmt1(v: Double): String = String.format(Locale.US, "%.1f", v)

/** Час запису у форматі «дд.мм гг:хх:сс». */
fun formatTime(ms: Long): String = SimpleDateFormat("dd.MM HH:mm:ss", Locale.getDefault()).format(Date(ms))
