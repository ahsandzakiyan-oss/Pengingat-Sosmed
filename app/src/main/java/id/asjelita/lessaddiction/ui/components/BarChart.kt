package id.asjelita.lessaddiction.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.asjelita.lessaddiction.ui.theme.La

/**
 * Grafik batang satu seri (mis. waktu layar per hari).
 * Batang tipis dengan ujung atas membulat 4dp yang bertumpu di garis dasar, celah antarbatang,
 * satu garis bantu tipis di nilai maksimum, dan batang terpilih disorot.
 * Ketuk batang untuk memilih; nilai batang terpilih ditampilkan di atas grafik oleh pemanggil.
 *
 * [values]: null = tidak ada data (digambar sebagai titik kecil di garis dasar).
 */
@Composable
fun BarChart(
    values: List<Long?>,
    selected: Int,
    onSelect: (Int) -> Unit,
    labels: List<String>,
    maxLabel: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    val colors = La.colors
    val max = (values.filterNotNull().maxOrNull() ?: 0L).coerceAtLeast(1L)
    val n = values.size.coerceAtLeast(1)

    Column(modifier.semantics { contentDescription = description }) {
        Text(maxLabel, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
        Spacer(Modifier.height(4.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(150.dp)
                .pointerInput(n) {
                    detectTapGestures { pos ->
                        val i = (pos.x / (size.width / n.toFloat())).toInt().coerceIn(0, n - 1)
                        onSelect(i)
                    }
                },
        ) {
            val slot = size.width / n
            val gap = maxOf(2.dp.toPx(), slot * if (n <= 7) 0.38f else 0.22f)
            val barW = (slot - gap).coerceAtLeast(2.dp.toPx())
            val radius = minOf(4.dp.toPx(), barW / 2)
            val base = size.height - 1.dp.toPx()

            // Garis bantu di nilai maksimum (tipis, samar) dan garis dasar.
            drawLine(colors.border, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx())
            drawLine(colors.border, Offset(0f, base), Offset(size.width, base), strokeWidth = 1.dp.toPx())

            values.forEachIndexed { i, v ->
                val x = i * slot + gap / 2
                val isSel = i == selected
                if (v == null) {
                    drawCircle(colors.track, radius = 2.dp.toPx(), center = Offset(x + barW / 2, base - 3.dp.toPx()))
                    return@forEachIndexed
                }
                val h = (v.toFloat() / max * (base - 2.dp.toPx())).coerceAtLeast(if (v > 0) 2.dp.toPx() else 0f)
                if (h <= 0f) return@forEachIndexed
                val color = if (isSel) colors.accent else colors.accent.copy(alpha = 0.38f)
                // Ujung atas membulat, bawah rata di garis dasar.
                val top = base - h
                val path = Path().apply {
                    addRoundRect(
                        androidx.compose.ui.geometry.RoundRect(
                            left = x, top = top, right = x + barW, bottom = base,
                            topLeftCornerRadius = CornerRadius(radius, radius),
                            topRightCornerRadius = CornerRadius(radius, radius),
                            bottomLeftCornerRadius = CornerRadius.Zero,
                            bottomRightCornerRadius = CornerRadius.Zero,
                        ),
                    )
                }
                drawPath(path, color)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { i, label ->
                Box(Modifier.weight(1f)) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (i == selected) colors.textPrimary else colors.textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
