package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.challenge.Landmark
import com.esf.calisthenics.core.domain.challenge.PoseMath
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** An elbow has the same angle whatever the shape of the camera's picture: every phone, upright or on its side. */
class V27PictureShapeTest {
    private val shapes = listOf(9.0 / 16, 3.0 / 4, 1.0, 4.0 / 3, 16.0 / 9)

    /** The model's points for a forearm at [degrees] from an upper arm that itself leans by [lean]. */
    private fun arm(degrees: Double, lean: Double, widthToHeight: Double): List<Landmark> {
        fun at(deg: Double) = Landmark((0.5 + 0.2 * cos(deg * PI / 180)) / widthToHeight, 0.5 + 0.2 * sin(deg * PI / 180))
        return listOf(at(lean), Landmark(0.5 / widthToHeight, 0.5), at(lean + degrees))
    }

    @Test
    fun `the elbow angle does not depend on the shape of the picture`() {
        for (shape in shapes) for (lean in listOf(0.0, 35.0, 80.0)) for (degrees in listOf(60.0, 90.0, 160.0)) {
            val (a, b, c) = PoseMath.inProportion(arm(degrees, lean, shape), shape)
            assertEquals("picture $shape, arm turned by $lean", degrees, PoseMath.angle(a, b, c), 0.01)
        }
    }

    @Test
    fun `the lean of the body does not depend on the shape of the picture`() {
        for (shape in shapes) {
            val (a, b) = PoseMath.inProportion(arm(90.0, 30.0, shape), shape)
            assertEquals("picture $shape", 30.0, PoseMath.fromHorizontal(b, a), 0.01)
        }
    }
}
