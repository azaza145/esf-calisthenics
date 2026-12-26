package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.events.City
import com.esf.calisthenics.core.domain.events.GeoPoint
import com.esf.calisthenics.core.domain.events.MapArea
import com.esf.calisthenics.core.domain.events.OwnEvents
import com.esf.calisthenics.core.domain.events.WorldMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.text.Normalizer
import java.util.zip.GZIPInputStream

class V25WorldMapTest {
    private val casa = GeoPoint(33.58321, -7.62014)

    @Test fun `small moves of the map look in the same area`() {
        val a = WorldMap.searchArea(MapArea(33.561, -7.648, 33.612, -7.59))!!
        assertEquals(MapArea(33.55, -7.65, 33.65, -7.55), a)
        assertEquals("the same after rounding", a, WorldMap.searchArea(a))
    }

    @Test fun `zoomed out too far or over the date line there is no search`() {
        assertNull(WorldMap.searchArea(MapArea(30.0, -10.0, 36.0, -2.0)))
        assertNull(WorldMap.searchArea(MapArea(-17.0, 179.9, -16.9, -179.9)))
    }

    @Test fun `the park list gives the parks of an area`() {
        val list = sequenceOf("-3350000\t15100000\t\t", "3358321\t-762014\thorizontal bar,rings\tParc Yasmina", "3358400\t-762000\t\t", "3358400\t5000000\t\tElsewhere", "", "not a park")
        val parks = WorldMap.parks(list, MapArea(33.55, -7.65, 33.65, -7.55))
        assertEquals(listOf("Parc Yasmina", "Workout park"), parks.map { it.title })
        assertEquals(casa, parks.first().at)
        assertEquals(listOf("Horizontal bar", "Rings"), parks.first().equipment)
        assertEquals("park/3358321/-762014", parks.first().id)
    }

    @Test fun `too many parks leaves the ones in the middle`() {
        val list = (0..1000).asSequence().map { "$it\t0\t\t" }
        val parks = WorldMap.parks(list, MapArea(0.0, 0.0, 0.01, 0.01))
        assertEquals(WorldMap.MAX_FOUND, parks.size)
        assertTrue(parks.all { it.at.lat in 0.0029..0.0071 })
    }

    private fun city(typed: String): String? {
        val file = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "app/src/main/assets/cities.bin") }.first { it.exists() }
        val plain = Normalizer.normalize(typed, Normalizer.Form.NFKD)
        return GZIPInputStream(file.inputStream()).bufferedReader().useLines { WorldMap.city(it, plain) }?.let { "${it.name}, ${it.country}" }
    }

    @Test fun `the city list in the app finds cities as people write them`() {
        for (typed in listOf("Casablanca", "casablanca ", "CASABLANCA, Maroc", "الدار البيضاء")) assertEquals("Casablanca, Morocco", city(typed))
        assertEquals("Marrakesh, Morocco", city("Marrakech"))
        assertEquals("Tangier, Morocco", city("Tanger"))
        assertEquals("Fes, Morocco", city("Fès"))
        assertEquals("Salé, Morocco", city("sale"))
        assertEquals("Ifrane, Morocco", city("Ifrane"))
        assertEquals("Paris, France", city("Paris"))
        assertEquals("Paris, Texas, USA", city("Paris, Texas"))
        assertEquals("Valencia, Spain", city("Valencia, Espagne"))
        assertEquals("New York City, New York, USA", city("new york"))
        assertEquals("São Paulo, Brazil", city("Sao Paulo"))
        assertEquals("Moscow, Russia", city("Москва"))
        assertNull(city("Xyzzyville"))
        assertNull("not another Rabat", city("Rabat, Japan"))
        assertNull(city(" , "))
    }

    @Test fun `it says when there are more cities of that name`() {
        val list = listOf("paris|lutece\tParis\tFrance\tfrance|fr\t48853\t2349\t2138551", "paris\tParis\tTexas, USA\ttexas|tx\t33661\t-95556\t24171", "broken paris")
        assertEquals(City("Paris", "France", GeoPoint(48.853, 2.349), others = true), WorldMap.city(list.asSequence(), "Paris"))
        assertEquals(false, WorldMap.city(list.asSequence(), "Paris, TX")!!.others)
        assertEquals(false, WorldMap.city(list.asSequence(), "Lutece")!!.others)
    }

    @Test fun `a place from the map keeps its point in the event text`() {
        val s = WorldMap.spot("Parc (Yasmina)", casa)
        assertEquals("Parc Yasmina (33.58321, -7.62014)", s.name)
        assertEquals(casa, WorldMap.coordinates(s.name))
        assertEquals("Parc Yasmina", WorldMap.label(s.name))
        val long = WorldMap.spot("x".repeat(200), GeoPoint(-33.5, -170.123456))
        assertTrue(long.name.length <= OwnEvents.MAX_PLACE)
        assertEquals(-170.12346, WorldMap.coordinates(long.name)!!.lon, 1e-9)
        assertNull(WorldMap.coordinates("Parc de la Ligue Arabe, Casablanca"))
        assertNull(WorldMap.coordinates("Nowhere (95.0, 10.0)"))
        assertEquals("Casablanca beach", WorldMap.label("Casablanca beach"))
    }

    @Test fun `small numbers are written plainly`() {
        assertEquals("0.00004", WorldMap.number(0.00004))
        assertEquals("-0.50000", WorldMap.number(-0.5))
    }

    @Test fun `distances are honest about being approximate`() {
        assertEquals(1112.0, WorldMap.distance(casa, GeoPoint(casa.lat + 0.01, casa.lon)), 2.0)
        assertEquals("about 100 m", WorldMap.distanceText(12.0))
        assertEquals("about 3 km", WorldMap.distanceText(2_900.0))
    }
}
