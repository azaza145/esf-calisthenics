package com.esf.calisthenics.hub

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.domain.events.GeoPoint
import com.esf.calisthenics.core.domain.events.NearYou
import com.esf.calisthenics.core.domain.events.WorldMap
import kotlinx.coroutines.launch

/** Opens the first of [uris] that an app on this phone can show. */
private fun openFirst(context: Context, vararg uris: String): Boolean =
    uris.any { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))) }.isSuccess }

/** Searches [query] in the phone's own map app, or on the web without one. A place from the world map opens at its exact point. */
internal fun openMap(context: Context, query: String): Boolean {
    val at = WorldMap.coordinates(query)
    val point = at?.let { "${WorldMap.number(it.lat)},${WorldMap.number(it.lon)}" }
    val app = if (point == null) Uri.encode(query) else "$point(${Uri.encode(WorldMap.label(query))})"
    return openFirst(context, "geo:0,0?q=$app", "https://www.google.com/maps/search/?api=1&query=${Uri.encode(point ?: query)}")
}

/** The same search around a point of the world map. */
internal fun openMapNear(context: Context, query: String, at: GeoPoint, zoom: Double): Boolean {
    val point = "${WorldMap.number(at.lat)},${WorldMap.number(at.lon)}"
    val z = zoom.toInt().coerceIn(2, 18)
    return openFirst(context, "geo:$point?z=$z&q=${Uri.encode(query)}", "https://www.google.com/maps/search/${Uri.encode(query)}/@$point,${z}z")
}

/** Parks, groups and competitions near the athlete. The app writes the search; the map app or browser answers it (see [NearYou]). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NearYouScreen(c: AppContainer, onBack: () -> Unit, onEvent: (String) -> Unit, onMap: () -> Unit) {
    val g = c.growth.growth.collectAsState(null).value ?: return // the saved city fills the box, so wait for it
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var city by rememberSaveable { mutableStateOf(g.city) }
    var spot by rememberSaveable { mutableStateOf("") }
    var none by remember { mutableStateOf(false) }
    val web: (String) -> Unit = { none = !openFirst(context, it) }

    Screen("Near you", "Places, groups, challenges", onBack) {
        HubTile("🗺 World map", "Workout parks around you or anywhere, your spots and your events", EsfColors.Accent, onMap)
        OutlinedTextField(
            city,
            { text -> city = text.take(NearYou.MAX_CITY); scope.launch { c.growth.update { it.copy(city = NearYou.cleanCity(text)) } } },
            label = { Text("City or area (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        Text("Empty: your map app searches around you.", color = EsfColors.TextMuted, fontSize = 12.sp)
        if (none) Text("No app on this phone can open this.", color = EsfColors.Loss)

        SectionHeader("Places to train")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NearYou.Place.entries.forEach { p -> OutlinedButton(onClick = { none = !openMap(context, NearYou.mapQuery(p, city)) }) { Text(p.label) } }
        }
        HubTile("🌍 Calisthenics Parks", "A world map of workout spots, on their website", EsfColors.Cyan) { web("https://calisthenics-parks.com/spots") }

        SectionHeader("Your spots")
        g.spots.forEach { s ->
            EsfCard(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text("📍 ${WorldMap.label(s.name)}", fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onEvent(s.name) }) { Text("Make an event here") }
                    OutlinedButton(onClick = { none = !(s.link?.let { openFirst(context, it) } == true || openMap(context, s.name)) }) { Text("Map") }
                    TextButton(onClick = { scope.launch { c.growth.update { NearYou.remove(it, s.id) } } }) { Text("Remove", color = EsfColors.Loss) }
                }
            }
        }
        OutlinedTextField(spot, { spot = it.take(500) }, label = { Text("Place name, or what you copied") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
        Text("In Google Maps: Share, Copy, then paste it here. Never a home address.", color = EsfColors.TextMuted, fontSize = 12.sp)
        val found = NearYou.spot(spot, city)
        if (found == null && spot.isNotBlank()) Text("Add the name of the place too.", color = EsfColors.Loss, fontSize = 13.sp)
        Button(
            onClick = { val s = found ?: return@Button; spot = ""; scope.launch { c.growth.update { NearYou.save(it, s) } } },
            enabled = found != null && g.spots.size < NearYou.MAX_SPOTS, modifier = Modifier.fillMaxWidth(),
        ) { Text("Save spot") }
        if (g.spots.size >= NearYou.MAX_SPOTS) Text("You have ${NearYou.MAX_SPOTS} spots. Remove one to add another.", color = EsfColors.TextMuted, fontSize = 13.sp)

        SectionHeader("Groups and challenges")
        NearYou.Web.entries.forEach { w ->
            HubTile(w.label, w.detail, EsfColors.Sakura) { web("https://www.google.com/search?q=${Uri.encode(w.query(city))}") }
        }
        HubTile("World federation (WSWCF)", "Official world competitions, on their website", EsfColors.Gold) { web("https://wswcf.org") }
        Text(
            "ESF doesn't check these results. Meet in a public place, in daylight, and tell someone where you are going. Under 18: go with a parent or another adult you trust. Test the bars before you train.",
            color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp),
        )
    }
}
