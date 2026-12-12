package id.asjelita.lessaddiction.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import id.asjelita.lessaddiction.R
import id.asjelita.lessaddiction.ui.theme.La

/** Judul layar besar + subjudul. */
@Composable
fun ScreenHeader(title: String, subtitle: String? = null) {
    Column(Modifier.padding(top = 20.dp, bottom = 20.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, color = La.colors.textPrimary)
        if (subtitle != null) {
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
        }
    }
}

/** Kartu bersudut bulat dengan garis tipis. */
@Composable
fun LaCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    var m = modifier
        .fillMaxWidth()
        .clip(shape)
        .background(La.colors.card)
        .border(BorderStroke(1.dp, La.colors.border), shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(padding), content = content)
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = La.colors.textSecondary,
        modifier = modifier.padding(start = 4.dp, top = 22.dp, bottom = 10.dp),
    )
}

/** Ikon garis tipis di dalam lingkaran halus. */
@Composable
fun IconBubble(@DrawableRes icon: Int, size: Dp = 40.dp) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(La.colors.surface),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = La.colors.textPrimary, modifier = Modifier.size(size * 0.5f))
    }
}

@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, phase: Int? = null) {
    LaCard(modifier = modifier, padding = 16.dp) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary, maxLines = 2, minLines = 2)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                value,
                style = MaterialTheme.typography.headlineSmall,
                color = if (phase == null) La.colors.textPrimary else La.colors.textSecondary,
                maxLines = 1,
            )
            if (phase != null) {
                Spacer(Modifier.width(8.dp))
                PhaseBadge(phase)
            }
        }
    }
}

/** Label kecil "Fase N" untuk fitur yang belum dibuat. */
@Composable
fun PhaseBadge(phase: Int) {
    Text(
        stringResource(R.string.phase_badge, phase),
        style = MaterialTheme.typography.labelSmall,
        color = La.colors.textSecondary,
        modifier = Modifier
            .border(1.dp, La.colors.border, RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
fun StatusPill(text: String, active: Boolean) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) La.colors.accent else La.colors.surface)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (active) La.colors.onAccent else La.colors.textSecondary),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (active) La.colors.onAccent else La.colors.textPrimary,
        )
    }
}

/** Tombol utama (isi putih) atau sekunder (garis). Bila [phase] diisi, tombol nonaktif dan diberi tanda fase. */
@Composable
fun LaButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    @DrawableRes icon: Int? = null,
    phase: Int? = null,
) {
    val enabled = phase == null
    val shape = RoundedCornerShape(16.dp)
    val bg = when {
        !enabled -> La.colors.surface
        primary -> La.colors.accent
        else -> La.colors.card
    }
    val fg = when {
        !enabled -> La.colors.textSecondary
        primary -> La.colors.onAccent
        else -> La.colors.textPrimary
    }
    Row(
        modifier
            .heightIn(min = 52.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, if (primary && enabled) La.colors.accent else La.colors.border, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (phase != null) {
            Spacer(Modifier.width(8.dp))
            PhaseBadge(phase)
        }
    }
}

/** Bilah kemajuan tipis dengan animasi halus. */
@Composable
fun ThinProgress(fraction: Float, modifier: Modifier = Modifier) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), animationSpec = tween(600), label = "progress")
    Box(
        modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(50))
            .background(La.colors.track),
    ) {
        Box(
            Modifier
                .fillMaxWidth(f)
                .height(6.dp)
                .clip(RoundedCornerShape(50))
                .background(La.colors.accent),
        )
    }
}

/** Keadaan kosong: ikon, judul, penjelasan, dan aksi opsional. */
@Composable
fun EmptyState(
    @DrawableRes icon: Int,
    title: String,
    description: String,
    action: (@Composable () -> Unit)? = null,
) {
    LaCard(padding = 24.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            IconBubble(icon, size = 52.dp)
            Spacer(Modifier.height(16.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = La.colors.textPrimary, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(description, style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary, textAlign = TextAlign.Center)
            if (action != null) {
                Spacer(Modifier.height(18.dp))
                action()
            }
        }
    }
}

/** Baris fitur: ikon, judul, penjelasan, dan isi kanan (tanda fase, tombol, dll.). */
@Composable
fun FeatureRow(
    @DrawableRes icon: Int,
    title: String,
    description: String,
    onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    var m = Modifier.fillMaxWidth()
    if (onClick != null) m = m.clickable(onClick = onClick)
    Row(m.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBubble(icon)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = La.colors.textPrimary)
            Spacer(Modifier.height(2.dp))
            Text(description, style = MaterialTheme.typography.bodyMedium, color = La.colors.textSecondary)
        }
        Spacer(Modifier.width(10.dp))
        trailing()
    }
}

@Composable
fun LaSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = La.colors.onAccent,
            checkedTrackColor = La.colors.accent,
            checkedBorderColor = La.colors.accent,
            uncheckedThumbColor = La.colors.textSecondary,
            uncheckedTrackColor = La.colors.surface,
            uncheckedBorderColor = La.colors.border,
        ),
    )
}

/** Pilihan berbentuk pil, satu yang aktif. */
@Composable
fun <T> ChoiceRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (on) La.colors.accent else La.colors.surface)
                    .border(1.dp, if (on) La.colors.accent else La.colors.border, RoundedCornerShape(14.dp))
                    .clickable(role = Role.RadioButton) { onSelect(value) }
                    .padding(vertical = 11.dp, horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (on) La.colors.onAccent else La.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Pilihan angka yang bisa digulir ke samping (mis. 10, 15, 20 menit). */
@Composable
fun <T> ChipScroller(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options.size) { i ->
            val (value, label) = options[i]
            val on = value == selected
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (on) La.colors.onAccent else La.colors.textPrimary,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (on) La.colors.accent else La.colors.surface)
                    .border(1.dp, if (on) La.colors.accent else La.colors.border, RoundedCornerShape(50))
                    .clickable(role = Role.RadioButton) { onSelect(value) }
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            )
        }
    }
}

@Composable
fun Divider() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(La.colors.border),
    )
}
