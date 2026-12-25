package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.events.GeoPoint
import com.esf.calisthenics.core.domain.events.MapArea
import com.esf.calisthenics.core.domain.events.OwnEvents
import com.esf.calisthenics.core.domain.events.WorldMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
