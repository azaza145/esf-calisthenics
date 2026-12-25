package com.esf.calisthenics.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OsmParksTest {
    @Test fun `reads points and areas, and leaves private ones out`() {
        val parks = OsmParks.parse(
            """{"version":0.6,"osm3s":{"copyright":"x"},"elements":[
            {"type":"node","id":1,"lat":33.5,"lon":-7.6,"tags":{"leisure":"fitness_station","fitness_station":"horizontal_bar;parallel_bars"}},
            {"type":"way","id":2,"center":{"lat":33.6,"lon":-7.5},"nodes":[1,2],"tags":{"name":"Parc Yasmina","sport":"calisthenics","fitness_station:rings":"yes"}},
            {"type":"node","id":3,"lat":33.7,"lon":-7.5,"tags":{"access":"private"}},
            {"type":"relation","id":4}]}""",
        )!!
        assertEquals(listOf("Parc Yasmina", "Workout park"), parks.map { it.title })
        assertEquals(listOf("Rings"), parks[0].equipment)
        assertEquals(listOf("Horizontal bar", "Parallel bars"), parks[1].equipment)
        assertEquals("node/1", parks[1].id)
    }

    @Test fun `a server that gave up is not an empty map`() {
        assertNull(OsmParks.parse("""{"elements":[],"remark":"runtime error: Query timed out"}"""))
        assertNull(OsmParks.parse("<html>Too busy</html>"))
        assertEquals(0, OsmParks.parse("""{"elements":[]}""")!!.size)
    }
}
