package com.dipandhali.hermesnative.ui.panels.scheduled

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Shape

/**
 * The rounded corners for a row at one position in a group.
 *
 * The outer edge of a group is rounded and the seams between its rows are not, so
 * the rows read as one container. `extraSmall` rather than zero for the inner
 * corners: a hairline radius keeps the seam from looking cut off, and it is what
 * lets the 2dp gap between rows read as a seam rather than as a gutter.
 *
 * Shared by the task list and the detail sheet. Both group their rows, and the two
 * have to agree — a list whose rows were rounded differently from the sheet that
 * opens out of them would read as two different designs for the same object.
 */
@Composable
fun segmentShape(corner: SegmentCorner): Shape {
    val outer = MaterialTheme.shapes.large
    val inner = MaterialTheme.shapes.extraSmall
    return when (corner) {
        SegmentCorner.Single -> outer
        SegmentCorner.Top -> outer.copy(bottomStart = inner.topStart, bottomEnd = inner.topStart)
        SegmentCorner.Bottom -> outer.copy(topStart = inner.topStart, topEnd = inner.topStart)
        SegmentCorner.Middle -> inner
    }
}
