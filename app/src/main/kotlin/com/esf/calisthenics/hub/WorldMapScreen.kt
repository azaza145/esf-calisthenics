package com.esf.calisthenics.hub

import android.Manifest
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.domain.events.GeoPoint
import com.esf.calisthenics.core.domain.events.MapArea
import com.esf.calisthenics.core.domain.events.NearYou
import com.esf.calisthenics.core.domain.events.OwnEvents
import com.esf.calisthenics.core.domain.events.Park
import com.esf.calisthenics.core.domain.events.WorldMap
import kotlinx.coroutines.launch
import kotlin.math.abs

/** What the athlete can open from the map: a park, one of their spots, or an event. */
private data class Found(val pin: Pin, val title: String, val detail: String, val place: String, val eventId: String? = null)

private const val WORLD_ZOOM = 1.0
private const val CITY_ZOOM = 12.0

/**
 * A map of the whole world with workout parks, the athlete's spots and their events. The approximate location is only asked
 * for by the button, and only moves the map. It is not saved; the map services see the area the map shows (see [WorldMap]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorldMapScreen(c: AppContainer, onBack: () -> Unit, onEvent: (String) -> Unit) {
    val g = c.growth.growth.collectAsState(null).value ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    // Kept as numbers, so that the map comes back to the same place.
    var lat by rememberSaveable { mutableStateOf(25.0) }
    var lon by rememberSaveable { mutableStateOf(5.0) }
    var zoom by rememberSaveable { mutableStateOf(WORLD_ZOOM) }
    var goTo by remember { mutableStateOf<MapEye?>(null) }
    var view by remember { mutableStateOf<MapArea?>(null) }
    var me by remember { mutableStateOf<GeoPoint?>(null) }
    var parks by remember { mutableStateOf<List<Park>>(emptyList()) }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var city by rememberSaveable { mutableStateOf(g.city) }
    var busy by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var offline by remember { mutableStateOf(false) }
    /** Look for parks as soon as the map stops on the place asked for. */
    var searchNext by remember { mutableStateOf(false) }

    fun search(area: MapArea) {
        busy = "Looking for parks…"
        note = null
        scope.launch {
            val found = ParkFinder.find(area)
            busy = null
            when {
                found == null -> note = "The park list can't be reached now. Try again in a minute, or use Google Maps."
                found.isEmpty() -> note = "No workout park is on this map here yet. Try Google Maps, or move the map."
                else -> parks = (parks + found).distinctBy { it.id }.takeLast(WorldMap.MAX_FOUND)
            }
        }
    }
    fun move(at: GeoPoint) {
        val here = view?.takeIf { abs(zoom - CITY_ZOOM) < 0.2 && WorldMap.distance(at, GeoPoint(lat, lon)) < 300 }?.let(WorldMap::searchArea)
        // The map doesn't say that it stopped when it was already there.
        if (here != null) search(here) else { searchNext = true; goTo = MapEye(at, CITY_ZOOM) }
    }
    fun locate() {
        busy = "Finding where you are…"
        note = null
        scope.launch {
            val at = if (WhereAmI.isOn(context)) WhereAmI.find(context) else null
            busy = null
            if (at != null) { me = at; move(at) }
            else note = if (WhereAmI.isOn(context)) "Your phone can't tell where it is now. Type a city instead." else "Location is off on this phone. Turn it on, or type a city."
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes ->
        if (yes) locate() else note = "Without your location, type a city or move the map. You can allow it later in the phone's settings."
    }
    // Already allowed, and nothing chosen yet: open on the athlete's own area.
    LaunchedEffect(Unit) { if (zoom == WORLD_ZOOM && WhereAmI.allowed(context)) locate() }

    val now = c.clock.nowMillis()
    val found = remember(parks, g.spots, g.ownEvents) {
        val events = g.ownEvents.filter { OwnEvents.isOpen(it, now) }.mapNotNull { e ->
            WorldMap.coordinates(e.place)?.let { Found(Pin("event/${e.id}", PinKind.EVENT, it), "🏟 ${e.name}", "Your event · ${WorldMap.label(e.place)}", e.place, e.id) }
        }
        val spots = g.spots.mapNotNull { s -> WorldMap.coordinates(s.name)?.let { Found(Pin("spot/${s.id}", PinKind.SPOT, it), "📍 ${WorldMap.label(s.name)}", "Your spot", s.name) } }
        val saved = spots.map { it.place }.toSet()
        events + spots + parks.map { p -> Found(Pin(p.id, PinKind.PARK, p.at), p.title, p.equipment.joinToString(" · ").ifEmpty { "Outdoor equipment" }, WorldMap.spot(p.title, p.at).name) }.filter { it.place !in saved }
    }
    val from = me ?: GeoPoint(lat, lon)
    val listed = remember(found, view, from) {
        val v = view
        found.filter { v == null || it.pin.at.lat in v.south..v.north && it.pin.at.lon in v.west..v.east }.sortedBy { WorldMap.distance(from, it.pin.at) }.take(40)
    }
    val open = found.firstOrNull { it.pin.id == chosen }
    val area = view?.let(WorldMap::searchArea)

    fun goToCity() {
        keyboard?.hide()
        busy = "Finding $city…"
        note = null
        scope.launch {
            val at = WhereAmI.city(context, NearYou.cleanCity(city))
            busy = null
            if (at != null) move(at) else note = "Your phone doesn't find this city. Check the name and the internet, or move the map."
        }
    }
    val top: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack, contentPadding = PaddingValues(0.dp)) { Text("← Back", color = EsfColors.Cyan) }
            Spacer(Modifier.width(8.dp))
            Text("World map", fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black, color = EsfColors.OnBackground)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                city, { text -> city = text.take(NearYou.MAX_CITY); scope.launch { c.growth.update { it.copy(city = NearYou.cleanCity(text)) } } },
                label = { Text("City") }, singleLine = true, modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { if (city.isNotBlank()) goToCity() }),
            )
            Button(onClick = { goToCity() }, enabled = city.isNotBlank() && busy == null) { Text("Go") }
        }
    }
    val map: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier.padding(vertical = 8.dp).clip(RoundedCornerShape(18.dp)).background(EsfColors.Surface)) {
            WorldMapView(
                eye = remember { MapEye(GeoPoint(lat, lon), zoom) }, goTo = goTo,
                pins = remember(found, me) { found.map { it.pin } + listOfNotNull(me?.let { Pin("me", PinKind.ME, it) }) }, chosen = chosen,
                onIdle = { eye, visible ->
                    lat = eye.at.lat; lon = eye.at.lon; zoom = eye.zoom; view = visible
                    val a = WorldMap.searchArea(visible)
                    // Coming back to this screen, or to a place already looked at, shows its parks again.
                    a?.let(ParkFinder::remembered)?.let { known -> parks = (parks + known).distinctBy { it.id }.takeLast(WorldMap.MAX_FOUND) }
                    if (searchNext && a != null) { searchNext = false; search(a) }
                },
                onPin = { chosen = it }, onProblem = { offline = it }, modifier = Modifier.fillMaxSize(),
            )
            val status = busy ?: if (offline) "The map needs internet." else null
            if (status != null) Text(status, fontWeight = FontWeight.Bold, color = EsfColors.OnBackground, modifier = Modifier.align(Alignment.TopCenter).padding(10.dp).clip(RoundedCornerShape(50)).background(EsfColors.Surface).padding(horizontal = 14.dp, vertical = 8.dp))
        }
    }
    val below: @Composable () -> Unit = {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { if (WhereAmI.allowed(context)) locate() else ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }, enabled = busy == null) { Text("Use my location") }
            OutlinedButton(onClick = { area?.let { search(it) } }, enabled = area != null && busy == null) { Text(if (area == null) "Zoom in to find parks" else "Find parks here") }
        }
        note?.let { Text(it, color = EsfColors.OnBackground, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)) }
        if (open != null) EsfCard(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Text(open.title, fontWeight = FontWeight.Bold)
            Text(open.detail + (me?.let { " · ${WorldMap.distanceText(WorldMap.distance(it, open.pin.at))}" } ?: ""), color = EsfColors.TextMuted, fontSize = 13.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (open.eventId != null) Button(onClick = { c.incomingEvent.value = open.eventId }) { Text("Open the event") }
                else Button(onClick = { onEvent(open.place) }) { Text("Make an event here") }
                if (open.pin.kind == PinKind.PARK) OutlinedButton(
                    onClick = { val s = WorldMap.spot(open.title, open.pin.at); chosen = "spot/${s.id}"; scope.launch { c.growth.update { NearYou.save(it, s) } } },
                    enabled = g.spots.size < NearYou.MAX_SPOTS,
                ) { Text("Save spot") }
                OutlinedButton(onClick = { if (!openMap(context, open.place)) note = "No app on this phone can open a map." }) { Text("Google Maps") }
                TextButton(onClick = { chosen = null }) { Text("Close") }
            }
        }
        else LazyColumn(Modifier.fillMaxWidth().heightIn(max = 200.dp), contentPadding = PaddingValues(bottom = 8.dp)) {
            items(listed, key = { it.pin.id }) { f ->
                Row(Modifier.fillMaxWidth().clickable { chosen = f.pin.id; goTo = MapEye(f.pin.at, maxOf(zoom, 14.0)) }.heightIn(min = 48.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(f.title, fontWeight = FontWeight.Bold, color = EsfColors.OnBackground)
                        Text(f.detail, color = EsfColors.TextMuted, fontSize = 12.sp)
                    }
                    me?.let { Text(WorldMap.distanceText(WorldMap.distance(it, f.pin.at)), color = EsfColors.TextMuted, fontSize = 12.sp) }
                }
            }
            item {
                TextButton(onClick = { if (!openMapNear(context, NearYou.Place.PARK.query, GeoPoint(lat, lon), zoom)) note = "No app on this phone can open a map." }) { Text("Search this area in Google Maps") }
                Text("Parks © OpenStreetMap contributors. Anyone can add them, so check before you travel. ESF does not save your location. The map services see the area you look at.", color = EsfColors.TextMuted, fontSize = 12.sp)
            }
        }
    }
    val screen = Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 12.dp)
    if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) Row(screen, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.widthIn(max = 380.dp).weight(1f).verticalScroll(rememberScrollState())) { top(); below() }
        map(Modifier.weight(1f).fillMaxHeight())
    }
    else Column(screen) {
        top()
        map(Modifier.fillMaxWidth().weight(1f))
        below()
    }
}
