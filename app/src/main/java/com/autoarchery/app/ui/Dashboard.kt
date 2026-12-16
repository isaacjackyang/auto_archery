package com.autoarchery.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val Mint = Color(0xff7af2d0)
internal val Slate = Color(0xff103348)

@Composable
internal fun SummaryPanel(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = Slate, contentColor = Color.White) {
        Column(Modifier.fillMaxWidth().background(Brush.linearGradient(
            listOf(Slate, Color(0xff0b4b55)))).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
internal fun StatStrip(vararg values: Pair<Int, String>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        values.forEachIndexed { i, (label, number) ->
            Column(Modifier.weight(1f)) {
                Text(stringResource(label), color = Color(0xffc6dee7), style = MaterialTheme.typography.labelMedium)
                Text(number, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold,
                    color = if (i == 0) Mint else Color.White)
            }
        }
    }
}

@Composable
internal fun PageTabs(labels: List<Int>, selected: Int, icons: List<ImageVector> = emptyList(), switch: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup().clip(RoundedCornerShape(15.dp))
        .background(MaterialTheme.colorScheme.surfaceContainer).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        labels.forEachIndexed { index, label ->
            val active = selected == index
            val ink = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                .background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent)
                .selectable(selected = active, role = Role.Tab, onClick = { switch(index) })
                .heightIn(min = 48.dp).padding(vertical = 6.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                icons.getOrNull(index)?.let { Icon(it, null, Modifier.size(20.dp), tint = ink) }
                Text(stringResource(label), color = ink, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
internal fun Heading(text: String, icon: ImageVector? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (icon != null) Icon(icon, null, Modifier.size(21.dp), tint = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun SheetPanel(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}
