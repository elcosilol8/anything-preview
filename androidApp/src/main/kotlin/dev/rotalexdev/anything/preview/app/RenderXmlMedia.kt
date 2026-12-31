package dev.rotalexdev.anything.preview.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rotalexdev.anything.preview.xml.SearchViewNode
import dev.rotalexdev.anything.preview.xml.VideoViewNode
import dev.rotalexdev.anything.preview.xml.WebViewNode

/**
 * SearchView, WebView and VideoView previews. Web/video content needs a
 * browser/media engine, so these draw the widget chrome around the
 * declared URL/source and label the placeholder honestly.
 */

@Composable
internal fun RenderSearchView(node: SearchViewNode, modifier: Modifier) {
    if (node.isIconified) {
        Box(
            modifier.size(48.dp)
                .border(1.dp, Color.Gray, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            MagnifierIcon()
        }
        return
    }
    var query by remember(node.id, node.query) { mutableStateOf(node.query) }
    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        modifier = modifier.fillMaxWidth().then(
            if (node.maxWidthDp > 0f) Modifier.widthIn(max = node.maxWidthDp.dp) else Modifier,
        ),
        placeholder = node.queryHint?.let { hint -> { Text(hint) } },
        leadingIcon = { MagnifierIcon() },
        trailingIcon = if (node.submitButtonEnabled) {
            { TextButton(onClick = {}) { Text("Buscar") } }
        } else {
            null
        },
        singleLine = true,
        enabled = node.common.enabled,
        shape = RoundedCornerShape(24.dp),
    )
}

/** Magnifying glass drawn with Canvas (no icon font dependency). */
@Composable
private fun MagnifierIcon() {
    Canvas(Modifier.size(20.dp)) {
        val center = Offset(size.width * 0.42f, size.height * 0.42f)
        drawCircle(
            color = Color.Gray,
            radius = size.minDimension * 0.32f,
            center = center,
            style = Stroke(width = 2.5f),
        )
        drawLine(
            color = Color.Gray,
            start = Offset(size.width * 0.66f, size.height * 0.66f),
            end = Offset(size.width * 0.92f, size.height * 0.92f),
            strokeWidth = 2.5f,
        )
    }
}

@Composable
internal fun RenderWebView(node: WebViewNode, modifier: Modifier) {
    Column(
        modifier.fillMaxWidth()
            .border(1.dp, Color.Gray, RoundedCornerShape(8.dp)),
    ) {
        // Browser chrome: address bar with the declared URL.
        Row(
            Modifier.fillMaxWidth()
                .background(Color(0xFFF1F1F1), RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("‹", fontSize = 18.sp, color = Color.Gray)
            Text("›", fontSize = 18.sp, color = Color.Gray)
            Box(
                Modifier.weight(1f)
                    .background(Color.White, RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    node.url ?: "about:blank",
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text("↻", fontSize = 16.sp, color = Color.Gray)
        }
        // Page placeholder: host title and skeleton lines, clearly labeled.
        Column(
            Modifier.fillMaxWidth().height(220.dp).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                node.host ?: "WebView",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            repeat(4) { line ->
                Box(
                    Modifier.fillMaxWidth(if (line == 3) 0.55f else 1f)
                        .height(12.dp)
                        .background(Color.LightGray, RoundedCornerShape(4.dp)),
                )
            }
            Text(
                "WebView · página no cargada en la preview",
                fontSize = 12.sp,
                color = Color.Gray,
            )
        }
    }
}

@Composable
internal fun RenderVideoView(node: VideoViewNode, modifier: Modifier) {
    Box(
        modifier.fillMaxWidth()
            .height(220.dp)
            .background(Color.Black, RoundedCornerShape(8.dp)),
    ) {
        node.sourceLabel?.let { label ->
            Text(
                label,
                modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
                color = Color.White,
                fontSize = 12.sp,
            )
        }
        // Center play button.
        Box(
            Modifier.align(Alignment.Center)
                .size(64.dp)
                .background(Color.White.copy(alpha = 0.2f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(28.dp)) {
                val path = Path().apply {
                    moveTo(size.width * 0.25f, size.height * 0.15f)
                    lineTo(size.width * 0.85f, size.height * 0.5f)
                    lineTo(size.width * 0.25f, size.height * 0.85f)
                    close()
                }
                drawPath(path, color = Color.White)
            }
        }
        // Transport controls: play, progress, time, fullscreen.
        Row(
            Modifier.align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("▶", color = Color.White, fontSize = 14.sp)
            LinearProgressIndicator(
                progress = { 0f },
                modifier = Modifier.weight(1f),
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.35f),
            )
            Text("0:00", color = Color.White, fontSize = 12.sp)
            Text("⛶", color = Color.White, fontSize = 14.sp)
        }
        Text(
            "VideoView · no se reproduce en la preview",
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 40.dp),
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 11.sp,
        )
    }
}
