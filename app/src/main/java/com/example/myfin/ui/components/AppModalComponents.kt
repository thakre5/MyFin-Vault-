package com.example.myfin.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.myfin.ui.theme.ModalRimBorder
import com.example.myfin.ui.theme.ModalScrimColor
import com.example.myfin.ui.theme.SheetDragHandleColor
import com.example.myfin.ui.theme.SheetSurface

/**
 * Shared bottom sheet chrome giving every sheet an elevated surface over AMOLED black,
 * a deeper backdrop scrim, and a curved top rim border with visible drag handle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    cornerRadius: Dp = 24.dp,
    shape: Shape = RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius),
    containerColor: Color = SheetSurface,
    scrimColor: Color = ModalScrimColor,
    tonalElevation: Dp = 0.dp,
    showDragHandle: Boolean = true,
    dragHandle: @Composable (() -> Unit)? = {
        AppBottomSheetDragHandle(cornerRadius = cornerRadius, showPill = showDragHandle)
    },
    content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        shape = shape,
        containerColor = containerColor,
        tonalElevation = tonalElevation,
        scrimColor = scrimColor,
        dragHandle = dragHandle,
        content = content
    )
}

@Composable
fun AppBottomSheetDragHandle(
    cornerRadius: Dp = 24.dp,
    showPill: Boolean = true
) {
    val rimColor = ModalRimBorder
    val pillColor = SheetDragHandleColor

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (showPill) 24.dp else 12.dp)
            .drawWithCache {
                val strokePx = 1.dp.toPx()
                val halfStroke = strokePx / 2f
                val r = cornerRadius.toPx().coerceAtMost(size.width / 2f)
                val arcBottom = (2f * r - halfStroke).coerceAtLeast(halfStroke + 1f)
                val endY = size.height.coerceAtLeast(r.coerceAtMost(size.height))
                val rimPath = Path().apply {
                    moveTo(halfStroke, r.coerceAtMost(endY))
                    arcTo(
                        rect = Rect(halfStroke, halfStroke, arcBottom, arcBottom),
                        startAngleDegrees = 180f,
                        sweepAngleDegrees = 90f,
                        forceMoveTo = false
                    )
                    lineTo((size.width - r).coerceAtLeast(r), halfStroke)
                    arcTo(
                        rect = Rect(
                            (size.width - 2f * r + halfStroke).coerceAtLeast(halfStroke),
                            halfStroke,
                            (size.width - halfStroke).coerceAtLeast(halfStroke + 1f),
                            arcBottom
                        ),
                        startAngleDegrees = 270f,
                        sweepAngleDegrees = 90f,
                        forceMoveTo = false
                    )
                }
                onDrawBehind {
                    drawPath(
                        path = rimPath,
                        color = rimColor,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (showPill) {
            Surface(
                modifier = Modifier
                    .padding(top = 6.dp, bottom = 2.dp)
                    .width(40.dp)
                    .height(4.dp),
                shape = CircleShape,
                color = pillColor
            ) {}
        }
    }
}
