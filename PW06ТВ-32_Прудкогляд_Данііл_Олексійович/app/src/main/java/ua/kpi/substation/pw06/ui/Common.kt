package ua.kpi.substation.pw06.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.kpi.substation.pw06.logic.Level
import ua.kpi.substation.pw06.logic.Status

/** Кольори станів: узгоджені на всіх екранах (норма — зелений, попередження — бурштиновий, аварія — червоний). */
object StatusColors {
    val ok = Color(0xFF2E7D32)
    val warn = Color(0xFFEF6C00)
    val crit = Color(0xFFC62828)
    fun of(s: Status) = when (s) { Status.NORMAL -> ok; Status.WARNING -> warn; Status.ALARM -> crit }
    fun of(l: Level) = when (l) { Level.OK -> ok; Level.WARN -> warn; Level.CRIT -> crit }
}

/**
 * Каркас будь-якого розділу: верхня панель із кнопкою «Назад» (стрілка) та заголовком.
 * Вміст отримує відступи від Scaffold; statusBarsPadding потрібен для edge-to-edge на Android 15.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LessonScaffold(title: String, onBack: () -> Unit, content: @Composable (PaddingValues) -> Unit) {
    // Зовнішній Surface зафарбовує все вікно (включно зі смугою статусу) кольором теми.
    Surface(Modifier.fillMaxSize()) { Scaffold(
        modifier = Modifier.statusBarsPadding(),
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, fontSize = 18.sp) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
            )
        },
    ) { padding -> Surface(Modifier.fillMaxSize().padding(padding)) { content(PaddingValues(0.dp)) } } }
}

/** Картка-секція із заголовком. */
@Composable
fun SectionCard(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            content()
        }
    }
}

/** Кольоровий «бейдж» стану. */
@Composable
fun StatusBadge(text: String, color: Color) {
    Surface(color = color, shape = RoundedCornerShape(8.dp)) {
        Text(text, color = Color.White, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
    }
}
