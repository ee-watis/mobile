package ua.kpi.ecodim.ui.audit

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.kpi.ecodim.domain.AuditReport
import ua.kpi.ecodim.domain.EnergyClass
import ua.kpi.ecodim.domain.Measure
import ua.kpi.ecodim.domain.SectionAudit
import ua.kpi.ecodim.domain.fmt
import ua.kpi.ecodim.ui.components.Banner
import ua.kpi.ecodim.ui.components.EmptyState
import ua.kpi.ecodim.ui.components.Hint
import ua.kpi.ecodim.ui.components.MaxContentWidth
import ua.kpi.ecodim.ui.components.Panel
import ua.kpi.ecodim.ui.components.ScreenPadding

@Composable
fun AuditScreen(viewModel: AuditViewModel, onOpenApartment: (Int) -> Unit) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val report = s.report
    if (report == null) {
        EmptyState(s.error ?: "Готуємо аудит…", loading = s.loading, action = "Повторити".takeIf { !s.loading }, onAction = viewModel::refresh)
        return
    }
    AuditContent(report, s.error, viewModel::refresh, onOpenApartment)
}

@Composable
private fun AuditContent(report: AuditReport, error: String?, onRefresh: () -> Unit, onOpenApartment: (Int) -> Unit) {
    val context = LocalContext.current
    Column(MaxContentWidth.verticalScroll(rememberScrollState()).padding(ScreenPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        error?.let { Banner("$it. Аудит побудовано за збереженими даними.", action = "Оновити", onAction = onRefresh) }
        Panel(title = "Клас енергоефективності") {
            report.sections.forEach { SectionRow(it) }
            Hint("За питомим споживанням на опалення, охолодження і гарячу воду, кВт·год/м² на рік")
        }
        Panel(title = "Незвично високе споживання") {
            if (report.anomalies.isEmpty()) Hint("Усі квартири споживають у звичайних межах")
            report.anomalies.forEach { a ->
                Row(Modifier.fillMaxWidth().clickable { onOpenApartment(a.apartment.number) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Квартира ${a.apartment.number}", style = MaterialTheme.typography.bodyLarge)
                        Hint("${a.monthlyPerM2.fmt()} кВт·год/м² на місяць, у ${a.ratio.fmt()} раза більше за медіану")
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Відкрити квартиру")
                }
            }
        }
        Panel(title = "Що варто зробити") {
            report.measures.forEachIndexed { i, m ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                MeasureRow(m)
            }
        }
        OutlinedButton({ context.share(report.asText()) }, Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Share, null, Modifier.size(18.dp))
            Text("Поділитися звітом", Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun SectionRow(a: SectionAudit) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Box(Modifier.size(40.dp).background(a.energyClass.color, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
        Text(a.energyClass.name, color = if (a.energyClass in EnergyClass.C..EnergyClass.E) Color.Black else Color.White, fontWeight = FontWeight.Bold)
    }
    Column(Modifier.weight(1f)) {
        Text(a.section.name, style = MaterialTheme.typography.bodyLarge)
        Hint("${a.section.floors} поверхів, ${a.section.areaM2.fmt(0)} м²")
    }
    Text(a.specificKwh.fmt(0), style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun MeasureRow(m: Measure) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(m.title, style = MaterialTheme.typography.bodyLarge)
    Hint(m.details)
    val energy = if (m.savedKwhYear > 0) "${m.savedKwhYear.fmt(0)} кВт·год і " else ""
    Text("Економія $energy${m.savedUahYear.fmt(0)} грн на рік", style = MaterialTheme.typography.bodyMedium)
    Hint("Вартість ${m.costUah.fmt(0)} грн, окупність ${m.paybackYears.fmt()} р.")
}

private val EnergyClass.color: Color
    get() = when (this) {
        EnergyClass.A -> Color(0xFF1B7F3B)
        EnergyClass.B -> Color(0xFF3E8E2F)
        EnergyClass.C -> Color(0xFFB9CF3A)
        EnergyClass.D -> Color(0xFFF5C928)
        EnergyClass.E -> Color(0xFFF09A2A)
        EnergyClass.F -> Color(0xFFD6582A)
        EnergyClass.G -> Color(0xFFB3261E)
    }

private fun Context.share(text: String) = startActivity(
    Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Поділитися звітом"),
)
