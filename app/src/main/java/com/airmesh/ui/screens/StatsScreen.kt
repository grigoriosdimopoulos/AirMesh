package com.airmesh.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.airmesh.R
import com.airmesh.ui.kit.Coin
import com.airmesh.ui.kit.Glide
import com.airmesh.ui.kit.LocalCalm
import com.airmesh.ui.kit.LocalTouch
import com.airmesh.ui.kit.Medal
import com.airmesh.ui.kit.Panel
import com.airmesh.ui.kit.RollingNumber
import com.airmesh.ui.kit.gilded
import com.airmesh.ui.kit.glass
import com.airmesh.ui.kit.shrinksToFit
import com.airmesh.ui.model.Day
import com.airmesh.ui.model.Person
import com.airmesh.ui.model.Rank
import com.airmesh.ui.model.StatsState
import com.airmesh.ui.rememberDates
import com.airmesh.ui.theme.Palette

@Composable
fun StatsScreen(state: StatsState, padding: PaddingValues) {
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = padding,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item("rank") { RankHeader(Rank.of(state.sent, state.carried)) }
        item("totals") { Totals(state) }
        item("week") { Week(state.week) }
        item("people") {
            Text(
                stringResource(R.string.stats_people),
                Modifier.fillMaxWidth().padding(start = 22.dp, top = 22.dp, bottom = 6.dp),
                style = MaterialTheme.typography.titleLarge,
            )
        }
        if (state.people.isEmpty()) item("nobody") {
            Text(
                stringResource(R.string.stats_people_empty),
                Modifier.fillMaxWidth().padding(horizontal = 22.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.Sand,
            )
        }
        items(state.people, key = { it.id }) { PersonRow(it, Modifier.animateItem()) }
    }
}

@Composable
private fun RankHeader(rank: Rank) {
    val titles = stringArrayResource(R.array.ranks)
    Column(
        Modifier.fillMaxWidth().padding(start = 16.dp, top = 10.dp, end = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Medal(rank.level, rank.progress, Modifier.size(232.dp))
        Text(titles[rank.level], Modifier.gilded(), style = MaterialTheme.typography.displaySmall)
        Text(
            if (rank.missing == 0) stringResource(R.string.rank_top)
            else pluralStringResource(R.plurals.rank_next, rank.missing, rank.missing, titles[rank.level + 1]),
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.Sand,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Totals(state: StatsState) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Total(state.sent, stringResource(R.string.stats_sent), Modifier.weight(1f))
        Total(state.received, stringResource(R.string.stats_received), Modifier.weight(1f))
        Total(state.carried, stringResource(R.string.stats_carried), Modifier.weight(1f))
    }
    if (state.onBoard > 0) {
        Row(
            Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            PulseDot(true)
            Text(
                pluralStringResource(R.plurals.stats_on_board, state.onBoard, state.onBoard),
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Sand,
            )
        }
    }
}

@Composable
private fun Total(value: Int, label: String, modifier: Modifier) {
    Panel(modifier, PaddingValues(horizontal = 6.dp, vertical = 14.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            RollingNumber(value, MaterialTheme.typography.headlineLarge, color = Palette.GoldLight)
            Text(
                label,
                Modifier.shrinksToFit(),
                style = MaterialTheme.typography.labelMedium,
                color = Palette.Sand,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// The week -----------------------------------------------------------------------------------

/** Checked against colour blindness and against the dark surface they stand on. */
private class Series(val color: Color, val label: Int, val value: (Day) -> Int)

private val AllSeries = listOf(
    Series(Color(0xFFC9922E), R.string.stats_sent) { it.sent },
    Series(Color(0xFF3F8FC4), R.string.stats_received) { it.received },
    Series(Color(0xFFC65B3F), R.string.stats_carried) { it.carried },
)
private val ChartHeight = 140.dp

@Composable
private fun Week(days: List<Day>) {
    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    val shown = selected?.let(days::getOrNull)
    val dates = rememberDates()
    Panel(Modifier.padding(horizontal = 16.dp)) {
        Text(shown?.let { dates.long(it.date) } ?: stringResource(R.string.stats_week), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        // The legend also tells the exact numbers, of the chosen day or of all seven.
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            for (series in AllSeries) {
                val value = if (shown != null) series.value(shown) else days.sumOf(series.value)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.padding(top = 4.dp).size(9.dp).background(series.color, CircleShape))
                    Column {
                        Text(
                            stringResource(series.label),
                            style = MaterialTheme.typography.labelMedium,
                            color = Palette.Sand,
                            maxLines = 1,
                        )
                        Text("$value", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        val top = niceTop(days.maxOfOrNull { it.total } ?: 0)
        Row(Modifier.height(ChartHeight + 24.dp)) {
            Column(Modifier.widthIn(min = 26.dp).padding(end = 6.dp).height(ChartHeight)) {
                Text("$top", style = MaterialTheme.typography.labelSmall, color = Palette.Dust)
                Spacer(Modifier.weight(1f))
                Text("0", style = MaterialTheme.typography.labelSmall, color = Palette.Dust)
            }
            Row(Modifier.weight(1f).fillMaxHeight().drawBehind { drawGrid() }) {
                days.forEachIndexed { index, day ->
                    DayColumn(day, index, top, selected == null || selected == index, Modifier.weight(1f)) {
                        selected = if (selected == index) null else index
                    }
                }
            }
        }
        if (days.sumOf { it.total } == 0) {
            Text(
                stringResource(R.string.stats_week_empty),
                Modifier.fillMaxWidth().padding(top = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Sand,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** An even number at the top of the axis, so that the line in the middle is a whole number too. */
private fun niceTop(highest: Int): Int {
    for (top in intArrayOf(4, 6, 8, 10)) if (highest <= top) return top
    var step = 1
    while (true) {
        for (top in intArrayOf(12, 16, 20, 30, 40, 50, 60, 80, 100)) if (highest <= top * step) return top * step
        step *= 10
    }
}

private fun DrawScope.drawGrid() {
    val height = ChartHeight.toPx()
    for (line in 0..2) {
        val y = height * line / 2
        drawLine(Palette.Hairline, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), alpha = if (line == 2) 1f else 0.5f)
    }
}

@Composable
private fun DayColumn(day: Day, index: Int, top: Int, bright: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val calm = LocalCalm.current
    val touch = LocalTouch.current
    val grown = remember { Animatable(if (calm) 1f else 0f) }
    LaunchedEffect(Unit) { grown.animateTo(1f, tween(900, 250 + index * 70, Glide)) }
    val strength by animateFloatAsState(if (bright) 1f else 0.35f, label = "strength")
    val dates = rememberDates()
    val words = AllSeries.map { "${it.value(day)} ${stringResource(it.label)}" }
    Column(
        modifier
            .fillMaxHeight()
            .clickable(remember { MutableInteractionSource() }, indication = null) {
                touch.tick()
                onClick()
            }
            .semantics(mergeDescendants = true) { contentDescription = "${dates.long(day.date)}: ${words.joinToString()}" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.fillMaxWidth().height(ChartHeight)) {
            val width = minOf(24.dp.toPx(), size.width * 0.56f)
            val gap = 2.dp.toPx()
            val parts = AllSeries.filter { it.value(day) > 0 }
            var bottom = size.height
            parts.forEachIndexed { part, series ->
                val height = size.height * series.value(day) / top * grown.value
                val round = if (part == parts.lastIndex) 4.dp.toPx() else 0f
                val body = Rect(
                    Offset((size.width - width) / 2, bottom - height),
                    Size(width, (height - if (part < parts.lastIndex) gap else 0f).coerceAtLeast(0f)),
                ).let { if (part < parts.lastIndex) it.translate(0f, gap) else it }
                val shape = Path().apply {
                    addRoundRect(RoundRect(body, CornerRadius(round), CornerRadius(round), CornerRadius.Zero, CornerRadius.Zero))
                }
                drawPath(shape, series.color, strength)
                bottom -= height
            }
        }
        Text(
            dates.weekday(day.date),
            Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.labelSmall,
            color = if (bright) Palette.Sand else Palette.Dust,
            maxLines = 1,
        )
    }
}

@Composable
private fun PersonRow(person: Person, modifier: Modifier) {
    Row(
        modifier
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .fillMaxWidth()
            .glass(RoundedCornerShape(24.dp))
            .padding(horizontal = 13.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Coin(person.name, size = 44.dp)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    person.name,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(shortTime(person.lastHeard), style = MaterialTheme.typography.labelMedium, color = Palette.Dust)
            }
            Text(
                stringResource(R.string.stats_person, person.sent, person.received, person.carried),
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Sand,
            )
        }
    }
}
