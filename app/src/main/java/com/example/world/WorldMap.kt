package com.example.world

/**
 * Pixel-locked normalized world coordinates (0f..1f) aligned directly against
 * the 10% / 5% grid overlay of diorama_winter/spring/summer/autumn.jpg (1080x1920).
 */
object WorldMap {

    data class Pt(val x: Float, val y: Float)

    // 4 stone cottage chimneys (exact top flue positions)
    val chimneys: List<Pt> = listOf(
        Pt(0.478f, 0.304f), // leftmost cottage
        Pt(0.635f, 0.246f), // topmost cottage
        Pt(0.916f, 0.296f), // upper-right cottage
        Pt(0.940f, 0.436f)  // lower-right cottage
    )

    // Cottage windows (warm amber glow at dusk/night & overcast winter)
    val windows: List<Pt> = listOf(
        // Cottage 1 (leftmost)
        Pt(0.558f, 0.376f),
        Pt(0.592f, 0.362f),
        Pt(0.560f, 0.338f),
        // Cottage 2 (topmost)
        Pt(0.668f, 0.320f),
        Pt(0.715f, 0.312f),
        Pt(0.695f, 0.280f),
        // Cottage 3 (upper-right)
        Pt(0.768f, 0.365f),
        Pt(0.818f, 0.376f),
        Pt(0.793f, 0.320f),
        // Cottage 4 (lower-right)
        Pt(0.810f, 0.506f),
        Pt(0.860f, 0.516f),
        Pt(0.831f, 0.460f)
    )

    // 4 vintage street lampposts (exact lamp globe positions)
    val streetLamps: List<Pt> = listOf(
        Pt(0.490f, 0.398f),
        Pt(0.648f, 0.348f),
        Pt(0.878f, 0.388f),
        Pt(0.652f, 0.504f)
    )

    // Festive evergreen tree in the central square
    val centralPine: Pt = Pt(0.716f, 0.405f)

    // Wooden benches for seated miniature villagers
    val benches: List<Pt> = listOf(
        Pt(0.625f, 0.448f), // plaza left bench
        Pt(0.684f, 0.468f), // plaza right bench
        Pt(0.815f, 0.858f)  // playground bench
    )

    // Ice fishing holes (Winter — well out on the open blue ice!)
    val iceFishingHoles: List<Pt> = listOf(
        Pt(0.175f, 0.565f),
        Pt(0.260f, 0.630f),
        Pt(0.132f, 0.660f)
    )

    // Pier & north shore fishing spots (Spring / Summer / Autumn)
    val pierFishingSpots: List<Pt> = listOf(
        Pt(0.365f, 0.558f), // upper pier tip
        Pt(0.380f, 0.672f), // lower pier tip
        Pt(0.290f, 0.486f)  // north shore rocks
    )

    // Summer swimming zone in shallow clear water
    val swimmerSpots: List<Pt> = listOf(
        Pt(0.145f, 0.595f),
        Pt(0.228f, 0.658f)
    )

    // Spring puddle / paper boat spots near shore
    val paperBoatSpots: List<Pt> = listOf(
        Pt(0.285f, 0.592f),
        Pt(0.228f, 0.628f),
        Pt(0.305f, 0.648f)
    )

    // Cobblestone path puddle ripple spots during rain
    val rainPuddles: List<Pt> = listOf(
        Pt(0.585f, 0.515f),
        Pt(0.625f, 0.625f),
        Pt(0.480f, 0.735f),
        Pt(0.415f, 0.855f),
        Pt(0.505f, 0.435f),
        Pt(0.768f, 0.405f)
    )

    // Lake area center & bounds
    val lakeCenter: Pt = Pt(0.205f, 0.600f)
    val lakeBoundsX: ClosedFloatingPointRange<Float> = 0.04f..0.38f
    val lakeBoundsY: ClosedFloatingPointRange<Float> = 0.47f..0.73f

    // Exact cobblestone path waypoints traced directly over the gray stone paths
    val pathNodes: List<Pt> = listOf(
        Pt(0.515f, 0.965f), // 0 south bottom entrance
        Pt(0.460f, 0.925f), // 1 south-west bend
        Pt(0.415f, 0.855f), // 2 lower path beside fence
        Pt(0.415f, 0.785f), // 3 west of playground
        Pt(0.480f, 0.735f), // 4 playground gate curve
        Pt(0.558f, 0.688f), // 5 lower pier junction
        Pt(0.624f, 0.625f), // 6 mid-south bend
        Pt(0.618f, 0.562f), // 7 approaching plaza south
        Pt(0.585f, 0.515f), // 8 central plaza junction
        Pt(0.500f, 0.482f), // 9 plaza west edge
        Pt(0.505f, 0.435f), // 10 northwest bend
        Pt(0.575f, 0.412f), // 11 outside cottage 1 door
        Pt(0.662f, 0.388f), // 12 outside cottage 2 path
        Pt(0.768f, 0.405f), // 13 between cottage 3 & pine
        Pt(0.842f, 0.422f), // 14 right of cottage 3
        Pt(0.688f, 0.515f), // 15 plaza southeast
        Pt(0.768f, 0.495f), // 16 outside cottage 4 door
        Pt(0.465f, 0.535f), // 17 upper pier base
        Pt(0.365f, 0.560f), // 18 upper pier tip
        Pt(0.465f, 0.685f), // 19 lower pier base
        Pt(0.380f, 0.672f), // 20 lower pier tip
        Pt(0.545f, 0.735f)  // 21 inside playground gate edge
    )

    val pathEdges: Map<Int, List<Int>> = mapOf(
        0 to listOf(1),
        1 to listOf(0, 2),
        2 to listOf(1, 3),
        3 to listOf(2, 4),
        4 to listOf(3, 5, 19, 21),
        5 to listOf(4, 6, 19),
        6 to listOf(5, 7),
        7 to listOf(6, 8),
        8 to listOf(7, 9, 15, 17),
        9 to listOf(8, 10, 17),
        10 to listOf(9, 11),
        11 to listOf(10, 12),
        12 to listOf(11, 13),
        13 to listOf(12, 14, 16),
        14 to listOf(13),
        15 to listOf(8, 16),
        16 to listOf(13, 15),
        17 to listOf(8, 9, 18),
        18 to listOf(17),
        19 to listOf(4, 5, 20),
        20 to listOf(19),
        21 to listOf(4)
    )

    // Fenced playground clearing interior (actual bounds: x 0.51..0.89, y 0.69..0.93)
    val snowmanSpot: Pt = Pt(0.715f, 0.790f)
    val childPlaySpots: List<Pt> = listOf(
        Pt(0.585f, 0.755f),
        Pt(0.665f, 0.750f),
        Pt(0.690f, 0.845f),
        Pt(0.768f, 0.818f),
        Pt(0.835f, 0.792f),
        Pt(0.608f, 0.880f)
    )
    val autumnLeafPiles: List<Pt> = listOf(
        Pt(0.660f, 0.835f),
        Pt(0.768f, 0.792f),
        Pt(0.578f, 0.458f)
    )
    val summerPicnicSpot: Pt = Pt(0.608f, 0.472f)

    // Pine tree perches for birds & squirrels
    val treePerches: List<Pt> = listOf(
        Pt(0.115f, 0.255f),
        Pt(0.245f, 0.215f),
        Pt(0.365f, 0.195f),
        Pt(0.085f, 0.365f),
        Pt(0.205f, 0.335f),
        Pt(0.515f, 0.165f),
        Pt(0.795f, 0.185f),
        Pt(0.920f, 0.218f),
        Pt(0.145f, 0.840f),
        Pt(0.265f, 0.885f),
        Pt(0.905f, 0.655f),
        Pt(0.716f, 0.400f)
    )

    // Sky twinkling star anchors above distant treeline
    val starAnchors: List<Pt> = listOf(
        Pt(0.07f, 0.03f), Pt(0.16f, 0.05f), Pt(0.24f, 0.02f), Pt(0.33f, 0.04f),
        Pt(0.41f, 0.025f), Pt(0.49f, 0.055f), Pt(0.58f, 0.02f), Pt(0.66f, 0.045f),
        Pt(0.74f, 0.03f), Pt(0.83f, 0.05f), Pt(0.91f, 0.025f), Pt(0.95f, 0.07f),
        Pt(0.53f, 0.09f), Pt(0.63f, 0.085f), Pt(0.78f, 0.09f), Pt(0.87f, 0.095f),
        Pt(0.30f, 0.075f), Pt(0.44f, 0.08f)
    )
}
