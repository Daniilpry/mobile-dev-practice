package ua.kpi.substation.rgr.domain

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

/** Збережений зріз режиму (доменне подання запису таблиці measurements). */
data class MeasurementPoint(
    val timestamp: Long,
    val u1: Double, val u2: Double,
    val p1: Double, val p2: Double,
    val q1: Double, val q2: Double,
    val t1LoadPct: Double, val t2LoadPct: Double,
    val t1Oil: Double, val t2Oil: Double,
    val tap1: Int, val tap2: Int,
    val t1On: Boolean, val t2On: Boolean,
    val frequency: Double
)

data class TransformerStats(
    val id: Int,
    val avgLoadPct: Double,
    val peakLoadPct: Double,
    val peakTime: Long,
    val fillFactor: Double,        // коефіцієнт заповнення графіка Kзп = Sсер / Smax
    val overloadHours: Double,
    val lossesMwh: Double,         // втрати енергії в трансформаторі
    val maxOilC: Double
)

data class LoadReport(
    val periodHours: Double,
    val points: Int,
    val transformers: List<TransformerStats>,
    val energyMwh: Double,
    val avgPowerFactor: Double,
    val voltageWithin5Pct: Double,     // частка часу з |ΔU| ≤ 5 %
    val voltageWithin10Pct: Double,    // частка часу з |ΔU| ≤ 10 % (норма ДСТУ EN 50160)
    val economicThresholdMva: Double,  // S_ек = Sном·√(2·P0/Pк)
    val lowLoadShare: Double,          // частка часу, коли S < S_ек при двох трансформаторах у роботі
    val possibleSavingMwh: Double,     // економія втрат при відключенні одного трансформатора у ці години
    val recommendations: List<String>
)

/**
 * Аналітика режимів роботи: завантаження трансформаторів, електроенергія, втрати,
 * якість напруги та економічний режим роботи трансформаторів.
 *
 * Втрати потужності в трансформаторі: ΔP = P0 + Pк·K², де K = S/Sном.
 * Межа економічного режиму двох однакових трансформаторів: S_ек = Sном·√(2·P0/Pк);
 * при S < S_ек вигідніше працювати одним трансформатором.
 */
object LoadAnalytics {

    fun economicThresholdMva(): Double = SubstationConfig.TRANSFORMER_RATED_MVA *
        sqrt(2 * SubstationConfig.NO_LOAD_LOSS_KW / SubstationConfig.SHORT_CIRCUIT_LOSS_KW)

    /** Втрати потужності, кВт, в одному трансформаторі при завантаженні [k] (в. о.). */
    fun transformerLossKw(k: Double): Double = SubstationConfig.NO_LOAD_LOSS_KW + SubstationConfig.SHORT_CIRCUIT_LOSS_KW * k * k

    fun analyze(points: List<MeasurementPoint>, settings: AutomationSettings = AutomationSettings()): LoadReport? {
        if (points.size < 2) return null
        val sorted = points.sortedBy { it.timestamp }
        val intervals = sorted.zipWithNext()
        val periodH = (sorted.last().timestamp - sorted.first().timestamp) / 3_600_000.0
        val sn = SubstationConfig.TRANSFORMER_RATED_MVA

        val stats = (1..2).map { t ->
            val loads = sorted.map { if (t == 1) it.t1LoadPct else it.t2LoadPct }
            val peakIdx = loads.indices.maxBy { loads[it] }
            var weighted = 0.0; var overloadH = 0.0; var lossKwh = 0.0
            for ((a, b) in intervals) {
                val dtH = (b.timestamp - a.timestamp) / 3_600_000.0
                val la = if (t == 1) a.t1LoadPct else a.t2LoadPct
                val lb = if (t == 1) b.t1LoadPct else b.t2LoadPct
                val on = if (t == 1) a.t1On else a.t2On
                weighted += (la + lb) / 2 * dtH
                if ((la + lb) / 2 > settings.overloadPercent) overloadH += dtH
                if (on) lossKwh += (transformerLossKw(la / 100) + transformerLossKw(lb / 100)) / 2 * dtH
            }
            val avg = if (periodH > 0) weighted / periodH else loads.average()
            val peak = loads[peakIdx]
            TransformerStats(
                id = t,
                avgLoadPct = avg.round(1),
                peakLoadPct = peak.round(1),
                peakTime = sorted[peakIdx].timestamp,
                fillFactor = if (peak > 0) (avg / peak).round(3) else 0.0,
                overloadHours = overloadH.round(2),
                lossesMwh = (lossKwh / 1000).round(3),
                maxOilC = sorted.maxOf { if (t == 1) it.t1Oil else it.t2Oil }.round(1)
            )
        }

        var energyMwh = 0.0; var pSum = 0.0; var sSum = 0.0
        var within5 = 0; var within10 = 0; var uCount = 0
        val sEk = economicThresholdMva()
        var lowLoadH = 0.0; var savingKwh = 0.0; var bothOnH = 0.0
        for ((a, b) in intervals) {
            val dtH = (b.timestamp - a.timestamp) / 3_600_000.0
            energyMwh += ((a.p1 + a.p2) + (b.p1 + b.p2)) / 2 * dtH
            if (a.t1On && a.t2On) {
                bothOnH += dtH
                val sTotal = (a.t1LoadPct + a.t2LoadPct) / 100 * sn
                if (sTotal < sEk) {
                    lowLoadH += dtH
                    val two = 2 * transformerLossKw(sTotal / 2 / sn)
                    val one = transformerLossKw(sTotal / sn)
                    savingKwh += (two - one) * dtH
                }
            }
        }
        for (p in sorted) {
            pSum += p.p1 + p.p2
            sSum += sqrt(p.p1.pow(2) + p.q1.pow(2)) + sqrt(p.p2.pow(2) + p.q2.pow(2))
            for (u in listOf(p.u1, p.u2)) {
                if (u <= 0.0) continue
                uCount++
                val dev = abs(u - SubstationConfig.NOMINAL_LV_KV) / SubstationConfig.NOMINAL_LV_KV
                if (dev <= 0.05) within5++
                if (dev <= 0.10) within10++
            }
        }

        val share5 = if (uCount > 0) within5.toDouble() / uCount else 0.0
        val share10 = if (uCount > 0) within10.toDouble() / uCount else 0.0
        val lowShare = if (bothOnH > 0) lowLoadH / bothOnH else 0.0
        val rec = mutableListOf<String>()
        stats.forEach { st ->
            if (st.peakLoadPct > settings.overloadPercent)
                rec += "Т${st.id}: пікове завантаження ${st.peakLoadPct} % перевищує ${settings.overloadPercent.toInt()} % — перерозподіліть навантаження фідерів між секціями."
            if (st.maxOilC > settings.oilTempMaxC)
                rec += "Т${st.id}: температура масла досягала ${st.maxOilC} °C — перевірте систему охолодження."
        }
        if (lowShare > 0.2)
            rec += "${(lowShare * 100).toInt()} % часу сумарне навантаження менше S_ек = ${"%.1f".format(Locale.US, sEk)} МВА: " +
                "у ці години економічно доцільно працювати одним трансформатором (економія ≈ ${"%.2f".format(Locale.US, savingKwh / 1000)} МВт·год за період)."
        if (share10 < 0.95)
            rec += "Напруга 10 кВ лише ${(share10 * 100).toInt()} % часу в межах ±10 % (норма ДСТУ EN 50160 — 95 %): перевірте уставки АРН."
        if (rec.isEmpty()) rec += "Режим роботи підстанції нормальний, зауважень немає."

        return LoadReport(
            periodHours = periodH.round(2),
            points = sorted.size,
            transformers = stats,
            energyMwh = energyMwh.round(2),
            avgPowerFactor = if (sSum > 0) (pSum / sSum).round(3) else 0.0,
            voltageWithin5Pct = share5.round(3),
            voltageWithin10Pct = share10.round(3),
            economicThresholdMva = sEk.round(2),
            lowLoadShare = lowShare.round(3),
            possibleSavingMwh = (savingKwh / 1000).round(3),
            recommendations = rec
        )
    }

    /** Експорт зрізів у CSV (роздільник «;», десяткова крапка) для аналізу в Excel. */
    fun toCsv(points: List<MeasurementPoint>): String {
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder("time;U1_kV;U2_kV;P1_MW;P2_MW;Q1_Mvar;Q2_Mvar;T1_load_pct;T2_load_pct;T1_oil_C;T2_oil_C;tap1;tap2;f_Hz\n")
        for (p in points.sortedBy { it.timestamp }) {
            sb.append(df.format(Date(p.timestamp))).append(';')
            listOf(p.u1, p.u2, p.p1, p.p2, p.q1, p.q2, p.t1LoadPct, p.t2LoadPct, p.t1Oil, p.t2Oil)
                .forEach { sb.append(String.format(Locale.US, "%.3f", it)).append(';') }
            sb.append(p.tap1).append(';').append(p.tap2).append(';').append(String.format(Locale.US, "%.3f", p.frequency)).append('\n')
        }
        return sb.toString()
    }

    fun fromTelemetry(tel: Telemetry) = MeasurementPoint(
        timestamp = tel.timestamp,
        u1 = tel.section(1).voltageKv, u2 = tel.section(2).voltageKv,
        p1 = tel.section(1).activeMw, p2 = tel.section(2).activeMw,
        q1 = tel.section(1).reactiveMvar, q2 = tel.section(2).reactiveMvar,
        t1LoadPct = tel.transformer(1).loadPercent, t2LoadPct = tel.transformer(2).loadPercent,
        t1Oil = tel.transformer(1).oilTempC, t2Oil = tel.transformer(2).oilTempC,
        tap1 = tel.transformer(1).tap, tap2 = tel.transformer(2).tap,
        t1On = tel.transformer(1).energized, t2On = tel.transformer(2).energized,
        frequency = tel.frequencyHz
    )
}
