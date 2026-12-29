package com.NoteRep.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.NoteRep.ui.theme.Ink

/** Every button is at least 64dp high. */
@Composable
fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, outlined: Boolean = false) {
    val sized = modifier.heightIn(min = 64.dp)
    val shape = RoundedCornerShape(20.dp)
    if (outlined) {
        OutlinedButton(onClick, sized, enabled, shape) { Text(text, textAlign = TextAlign.Center) }
    } else {
        Button(onClick, sized, enabled, shape) { Text(text, textAlign = TextAlign.Center) }
    }
}

/** A scrolling screen with a title and an optional back button. */
@Composable
fun ScreenColumn(title: String, onBack: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (onBack != null) {
            Row(Modifier.fillMaxWidth()) {
                TextButton(onBack, Modifier.heightIn(min = 56.dp).semantics { contentDescription = "Go back" }) { Text("← Back") }
            }
        }
        Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        content()
    }
}

/** A friendly cat drawn with simple shapes. */
@Composable
fun Mascot(modifier: Modifier = Modifier, size: Dp = 120.dp) {
    Canvas(modifier.size(size).semantics { contentDescription = "Pip the cat, your writing friend" }) {
        val w = this.size.width
        val h = this.size.height
        val fur = Color(0xFFF4A259)
        fun ear(x0: Float, x1: Float, x2: Float) = Path().apply {
            moveTo(w * x0, h * 0.45f)
            lineTo(w * x1, h * 0.05f)
            lineTo(w * x2, h * 0.28f)
            close()
        }
        drawPath(ear(0.14f, 0.18f, 0.45f), fur)
        drawPath(ear(0.86f, 0.82f, 0.55f), fur)
        drawOval(fur, Offset(w * 0.1f, h * 0.2f), Size(w * 0.8f, h * 0.75f))
        drawCircle(Ink, w * 0.05f, Offset(w * 0.35f, h * 0.5f))
        drawCircle(Ink, w * 0.05f, Offset(w * 0.65f, h * 0.5f))
        drawCircle(Color(0xFF9B3D3D), w * 0.035f, Offset(w * 0.5f, h * 0.64f))
        val line = Stroke(width = w * 0.025f)
        drawArc(Ink, 0f, 180f, false, Offset(w * 0.38f, h * 0.62f), Size(w * 0.12f, h * 0.12f), style = line)
        drawArc(Ink, 0f, 180f, false, Offset(w * 0.5f, h * 0.62f), Size(w * 0.12f, h * 0.12f), style = line)
        for (dy in listOf(0.62f, 0.72f)) {
            drawLine(Ink, Offset(w * 0.02f, h * (dy - 0.03f)), Offset(w * 0.27f, h * dy), w * 0.015f)
            drawLine(Ink, Offset(w * 0.98f, h * (dy - 0.03f)), Offset(w * 0.73f, h * dy), w * 0.015f)
        }
    }
}
