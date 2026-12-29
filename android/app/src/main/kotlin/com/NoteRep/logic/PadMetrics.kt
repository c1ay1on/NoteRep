package com.NoteRep.logic

/** Geometry of the ruled writing page, in dp. All pad strokes are stored in these units. */
object PadMetrics {
    const val PITCH = 110f
    const val BASELINE_FRACTION = 0.75f
    const val X_HEIGHT_FRACTION = 0.35f
    const val MIN_POINT_DISTANCE = 2f
    const val ERASER_RADIUS = 24f

    fun baselineY(line: Int): Float = line * PITCH + PITCH * BASELINE_FRACTION
    fun midlineY(line: Int): Float = baselineY(line) - PITCH * X_HEIGHT_FRACTION
}
