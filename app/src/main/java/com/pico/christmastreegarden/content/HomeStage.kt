package com.pico.christmastreegarden.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TextField
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import com.pico.spatial.ui.foundation.material.backgroundMaterial

@Composable
fun HomeStage() {
    val context = LocalContext.current
    val state = remember { GardenState() }
    val scene = remember { TreeScene(context, state) }
    var composing by remember { mutableStateOf(false) }

    DisposableEffect(scene) {
        onDispose { scene.dispose() }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        SpatialView(
            modifier =
                Modifier.fillMaxSize().pointerInput(context) {
                    detectSpatialTapGesture(
                        context = context,
                        targetedToEntity = TargetEntity.any(),
                    ) { result ->
                        scene.onTap(result.targetEntity)
                    }
                },
            initial = { content, _ -> scene.build { entity -> content.addEntity(entity) } },
            update = { _, _ -> scene.update() },
        )

        GardenHud(
            state = state,
            onPlant = scene::plant,
            onWater = scene::water,
            onSweep = scene::sweep,
            onSelectOrnament = scene::selectOrnament,
            onWriteNote = { composing = true },
            onToggleTime = scene::toggleDayNight,
            modifier = Modifier.align(Alignment.BottomStart).padding(24.dp),
        )
    }

    if (composing) {
        NoteComposer(
            onSave = { text ->
                scene.addNote(text)
                composing = false
            },
            onCancel = { composing = false },
        )
    }

    state.openedNote?.let { note ->
        NoteViewer(note = note, onClose = { state.openedNote = null })
    }
}

@Composable
private fun GardenHud(
    state: GardenState,
    onPlant: () -> Unit,
    onWater: () -> Unit,
    onSweep: () -> Unit,
    onSelectOrnament: (OrnamentKind) -> Unit,
    onWriteNote: () -> Unit,
    onToggleTime: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .width(430.dp)
                .backgroundMaterial()
                .clip(RoundedCornerShape(28.dp))
                .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text = "圣诞树花园", fontSize = 26.sp)
        Text(
            text = "阶段：${state.stage.label}    成长 ${(state.growth * 100f).toInt()}%",
            fontSize = 16.sp,
        )
        Text(
            text = "积雪 ${(state.snowCover * 100f).toInt()}%    挂件 ${state.ornaments} 个    " +
                "糖果 ${state.candies} 颗    便签 ${state.notes.size} 张",
            fontSize = 16.sp,
        )
        Text(
            text = if (state.isNight) "现在是夜晚，树顶的星星亮着" else "现在是白天",
            fontSize = 16.sp,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.stage == GrowthStage.EMPTY) {
                Button(onClick = onPlant) { Text("播下种子") }
            }
            Button(onClick = onWater) { Text("浇水") }
            Button(onClick = onSweep) { Text("扫雪") }
            Button(onClick = onToggleTime) { Text(if (state.isNight) "切到白天" else "切到夜晚") }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OrnamentToggle(state, OrnamentKind.BALL, onSelectOrnament)
            OrnamentToggle(state, OrnamentKind.GINGERBREAD, onSelectOrnament)
            OrnamentToggle(state, OrnamentKind.STAR, onSelectOrnament)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onWriteNote) { Text("写一张便签") }
        }

        Text(text = state.message, fontSize = 15.sp)
    }
}

@Composable
private fun OrnamentToggle(
    state: GardenState,
    kind: OrnamentKind,
    onSelectOrnament: (OrnamentKind) -> Unit,
) {
    val selected = state.selectedOrnament == kind
    Button(onClick = { onSelectOrnament(kind) }) {
        Text(text = if (selected) "已拿起：${kind.label}" else kind.label)
    }
}

@Composable
private fun NoteComposer(onSave: (String) -> Unit, onCancel: () -> Unit) {
    var text by remember { mutableStateOf("") }
    Box(
        modifier = Modifier.fillMaxSize().backgroundMaterial(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier =
                Modifier.width(520.dp)
                    .backgroundMaterial()
                    .clip(RoundedCornerShape(28.dp))
                    .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(text = "写一张圣诞便签", fontSize = 24.sp)
            TextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("写点祝福，或者一段待办…") },
                maxLines = 4,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { onSave(text) }) { Text("贴到树枝上") }
                Button(onClick = onCancel) { Text("取消") }
            }
        }
    }
}

@Composable
private fun NoteViewer(note: GardenNote, onClose: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().backgroundMaterial(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier =
                Modifier.width(460.dp)
                    .backgroundMaterial()
                    .clip(RoundedCornerShape(28.dp))
                    .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(text = "树枝上的便签 #${note.id}", fontSize = 22.sp)
            Text(text = note.text, fontSize = 18.sp, color = Color(0xFFFFF3C4))
            Button(onClick = onClose) { Text("收好") }
        }
    }
}
