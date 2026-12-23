package ru.smartcampus.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun EntranceImage(modifier: Modifier = Modifier, onError: () -> Unit = {}) {
    val bitmap = rememberCampusImage(0, onError = onError)
    if (bitmap != null) Image(bitmap, null, modifier, contentScale = ContentScale.Crop)
    else Box(modifier.background(Pine))
}

@Composable
fun ActionButton(
    label: String, onClick: () -> Unit, icon: String?,
    modifier: Modifier = Modifier, soft: Boolean = false,
    trailingIcon: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    Button(
        onClick, modifier.fillMaxWidth().heightIn(min = 54.dp),
        shape = RoundedCornerShape(26.dp),
        border = if (soft) BorderStroke(1.dp, colors.outlineVariant) else null,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (soft) colors.surface else colors.primary,
            contentColor = if (soft) colors.onSurface else colors.onPrimary,
        ),
    ) {
        if (icon != null) { Glyph(icon, 19); Spacer(Modifier.width(8.dp)) }
        Text(label, Modifier.weight(1f, fill = false), textAlign = TextAlign.Center)
        if (trailingIcon != null) { Spacer(Modifier.width(8.dp)); Glyph(trailingIcon, 18) }
    }
}

@Composable
fun PineIconButton(icon: String, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.size(48.dp).clip(CircleShape).background(colors.surface)
        .border(1.dp, colors.outlineVariant, CircleShape)
        .semantics { contentDescription = label }.clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Glyph(icon, tint = colors.onSurface)
    }
}

@Composable
fun TopActions(state: PineState, actions: PineActions) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        val count = state.unread.size
        Box {
            PineIconButton("Bell", if (count == 0) "Изменения" else "Изменения, новых $count", actions::changes)
            if (count > 0) Box(Modifier.padding(start = 25.dp, top = 9.dp).size(13.dp)
                .background(Color(0xFFEC672D), CircleShape).border(2.dp, MaterialTheme.colorScheme.surface, CircleShape))
        }
        PineIconButton("Ellipsis", "Профиль", actions::session)
    }
}

@Composable
fun Bar(title: String, back: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(16.dp, 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PineIconButton("ArrowLeft", "Назад", back)
        Text(title, Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Box(Modifier.sizeIn(minWidth = 48.dp)) { trailing() }
    }
}

@Composable
internal fun EmptyPage(
    icon: String,
    title: String,
    caption: String = "",
    compact: Boolean = false,
    buttons: @Composable ColumnScope.() -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val height = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val minHeight = minOf(if (compact) 330.dp else 465.dp, height * .65f)
    Column(
        Modifier.fillMaxWidth().heightIn(min = minHeight).padding(horizontal = if (compact) 2.dp else 18.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(77.dp).background(colors.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
            Glyph(icon, 38, colors.secondary)
        }
        Spacer(Modifier.height(23.dp))
        Text(title, fontFamily = Geologica, fontSize = 23.sp, fontWeight = FontWeight.SemiBold,
            lineHeight = 27.sp, letterSpacing = (-1).sp, textAlign = TextAlign.Center)
        if (caption.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(caption, Modifier.widthIn(max = 271.dp), color = colors.onSurfaceVariant, fontSize = 15.sp, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(if (caption.isEmpty()) 14.dp else 23.dp))
        buttons()
    }
}
