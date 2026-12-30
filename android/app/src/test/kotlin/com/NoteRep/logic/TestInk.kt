package com.NoteRep.logic

import com.NoteRep.model.InkPoint
import com.NoteRep.model.Stroke

/** A two-point stroke from corner to corner of the given box. */
fun stroke(left: Float, top: Float, right: Float, bottom: Float, t: Long = 0L) =
    Stroke(listOf(InkPoint(left, top, t), InkPoint(right, bottom, t + 10)))
