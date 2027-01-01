package io.stargaze.explorer.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.stargaze.explorer.astro.showingJ2000
import io.stargaze.explorer.sky.Constellation
import io.stargaze.explorer.sky.SkyCatalog
import io.stargaze.explorer.ui.LocalInk
import io.stargaze.explorer.ui.SkyModel
import io.stargaze.explorer.ui.Type

/** All 88 constellations. The ones already recorded are drawn in gold. */
@Composable
fun AtlasPage(model: SkyModel, catalog: SkyCatalog, onOpen: (Constellation) -> Unit) {
    val ink = LocalInk.current
    val logs by model.logs.collectAsState(); val place by model.place.collectAsState(); val plan by model.tonight.collectAsState()
    val seen = remember(logs, catalog) { logs.mapNotNull { catalog.named(it.constellationName)?.id }.toSet() }
    var query by rememberSaveable { mutableStateOf("") }
    val groups = remember(place, plan?.night, query, catalog) {
        val (rise, never) = catalog.constellations.filter { query.isBlank() || it.korean.contains(query.trim()) || it.latin.contains(query.trim(), true) || it.id.equals(query.trim(), true) }
            .partition { it.rises(place.site.latitude) }
        val night = plan?.night
        val (tonight, later) = rise.partition { night?.showingJ2000(it.direction, 20.0) != null }
        listOf("오늘 밤 뜨는 별자리" to tonight, "다른 철에 뜨는 별자리" to later, "${place.name}에서는 보기 어려운 별자리" to never).map { (t, l) -> t to l.sortedBy { it.korean } }.filter { it.second.isNotEmpty() }
    }
    Box(Modifier.fillMaxSize().background(ink.night.copy(alpha = 0.84f))) {
        LazyVerticalGrid(
            GridCells.Adaptive(104.dp), Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Text("여든여덟 별자리", style = Type.name, color = ink.star)
                    Text(if (seen.isEmpty()) "기록한 별자리는 금빛으로 그려져요" else "${seen.size}개를 기록했어요", style = Type.body, color = ink.quiet)
                    Field("이름으로 찾기", query, onChange = { query = it })
                }
            }
            if (groups.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Text("그런 이름의 별자리가 없어요", style = Type.body, color = ink.quiet) }
            for ((title, list) in groups) {
                item(span = { GridItemSpan(maxLineSpan) }, key = title) { Text("$title ${list.size}", Modifier.padding(top = 18.dp), style = Type.head, color = ink.quiet) }
                items(list, key = { it.id }) { c ->
                    val mine = c.id in seen
                    Column(Modifier.fillMaxWidth().clickable { onOpen(c) }.semantics(mergeDescendants = true) { contentDescription = c.korean + if (mine) ", 기록함" else "" }, horizontalAlignment = Alignment.CenterHorizontally) {
                        FigureChart(catalog, c, lit = mine, Modifier.fillMaxWidth().aspectRatio(1f))
                        Text(c.korean, Modifier.padding(top = 4.dp), style = Type.body, color = if (mine) ink.gold else ink.star, textAlign = TextAlign.Center, maxLines = 1)
                    }
                }
            }
        }
    }
}
