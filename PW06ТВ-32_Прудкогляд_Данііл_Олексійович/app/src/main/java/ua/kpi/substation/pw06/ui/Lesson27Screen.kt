package ua.kpi.substation.pw06.ui

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.security.MessageDigest

/** Відомості про збірку, зчитані з PackageManager під час роботи застосунку. */
private data class BuildInfo(
    val version: String, val code: Long, val debuggable: Boolean, val targetSdk: Int, val minSdk: Int,
    val apkSize: Long, val signer: String, val device: String,
)

private fun readBuildInfo(ctx: android.content.Context): BuildInfo {
    val pm = ctx.packageManager
    val pi = pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
    val ai = ctx.applicationInfo
    // SHA-256 відбиток сертифіката підпису: збігається з тим, що показує apksigner/keytool.
    val signer = pi.signingInfo?.apkContentsSigners?.firstOrNull()?.let { sig ->
        MessageDigest.getInstance("SHA-256").digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }.take(24) + "…"
    } ?: "невідомо"
    return BuildInfo(
        version = pi.versionName ?: "?", code = pi.longVersionCode,
        debuggable = ai.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0,
        targetSdk = ai.targetSdkVersion, minSdk = ai.minSdkVersion,
        apkSize = File(ai.sourceDir).length(), signer = signer,
        device = "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
    )
}

private data class Slide(val title: String, val lines: List<String>)

/** Слайди презентації проєкту (відображаються горизонтальним pager-ом). */
private val slides = listOf(
    Slide("Substation: застосунок оператора підстанції", listOf("Варіант 17: підстанція з автоматизованим управлінням", "Kotlin · Jetpack Compose · Material 3", "Практична робота № 6 (ПЗ 21–27)")),
    Slide("Проблема і мета", listOf("Оператору потрібні телеметрія, журнали, документи й звіти в одному застосунку", "Мета: показати дані наочно, зберігати їх, ділитися звітами, контролювати ресурси пристрою")),
    Slide("Архітектура", listOf("UI: Compose + Navigation (меню з 7 розділів)", "ViewModel + StateFlow, чиста логіка в пакеті logic", "Сховище: файли CSV/JSON у filesDir, FileProvider для обміну")),
    Slide("Можливості", listOf("Анімована візуалізація телеметрії", "Імпорт/експорт CSV та JSON (SAF)", "Фото й документи об'єктів, PDF-звіти", "Моніторинг батареї, пам'яті, сховища, мережі")),
    Slide("Якість", listOf("Unit-тести логіки (JUnit, coroutines-test)", "UI-тести Compose на емуляторі", "Самоперевірка в застосунку, покриття JaCoCo")),
    Slide("Збірка і підпис", listOf("signingConfigs через keystore.properties (поза git)", "R8: minify + shrinkResources", "AAB для Google Play, APK для встановлення", "apksigner verify перевіряє підпис")),
    Slide("Публікація в Google Play", listOf("Акаунт розробника, застосунок у Play Console", "Листинг: назва, опис, скриншоти, іконка, політика конфіденційності", "Тестові треки: internal → closed → open → production", "Play App Signing, перевірка форми Data safety")),
    Slide("Підсумки та розвиток", listOf("Усі 7 розділів реалізовані й перевірені на емуляторі", "Далі: віддалена телеметрія, push-сповіщення про аварії, локалізація", "Дякую за увагу!")),
)

/**
 * ПЗ 27. Збірка релізу та публікація: фактичні дані поточної збірки (версія, підпис, режим debug/release,
 * розмір APK), перелік кроків публікації та презентація проєкту у вигляді слайдів.
 * Саму публікацію в Play Market не виконано (потрібен платний акаунт розробника).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Lesson27Screen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val info = remember { readBuildInfo(ctx) }
    LessonScaffold("ПЗ 27 · Реліз і презентація", onBack) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionCard("Поточна збірка") {
                val rows = listOf(
                    "Версія" to "${info.version} (code ${info.code})",
                    "Тип збірки" to if (info.debuggable) "debug (debuggable = true)" else "release (debuggable = false)",
                    "SDK" to "min ${info.minSdk} · target ${info.targetSdk}",
                    "Розмір APK" to "%.2f МБ".format(java.util.Locale.ROOT, info.apkSize / 1048576.0),
                    "Підпис SHA-256" to info.signer,
                    "Пристрій" to info.device,
                )
                rows.forEach { (k, v) ->
                    Row { Text("$k: ", fontWeight = FontWeight.SemiBold, fontSize = 13.sp); Text(v, fontSize = 13.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.testTag("bi_$k")) }
                }
            }
            SectionCard("Кроки публікації (Google Play)") {
                listOf(
                    "1. Зібрати підписаний AAB: ./gradlew bundleRelease",
                    "2. Створити застосунок у Play Console, заповнити листинг і Data safety",
                    "3. Додати політику конфіденційності, скриншоти, іконку 512×512",
                    "4. Завантажити AAB на внутрішній тестовий трек, перевірити",
                    "5. Пройти закрите/відкрите тестування, подати на production-огляд",
                ).forEach { Text(it, fontSize = 12.sp) }
                Text("У цій роботі публікацію не виконано (потрібен акаунт розробника).", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SectionCard("Презентація проєкту — гортайте вліво/вправо") {
                val pager = rememberPagerState { slides.size }
                HorizontalPager(pager, Modifier.fillMaxWidth().height(270.dp).testTag("slides")) { i ->
                    val s = slides[i]
                    Column(
                        Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("${i + 1}/${slides.size}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(s.title, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        s.lines.forEach { Text("• $it", fontSize = 13.sp, color = MaterialTheme.colorScheme.onPrimaryContainer) }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    repeat(slides.size) { i ->
                        Box(Modifier.padding(3.dp).size(8.dp).background(if (pager.currentPage == i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape))
                    }
                }
            }
        }
    }
}
