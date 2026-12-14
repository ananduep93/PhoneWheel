package com.anandu.phonewheel.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anandu.phonewheel.ControlLayout
import com.anandu.phonewheel.ControllerState
import com.anandu.phonewheel.DefaultLayouts
import com.anandu.phonewheel.Element
import com.anandu.phonewheel.ElementKind
import com.anandu.phonewheel.SettingsStore
import com.anandu.phonewheel.XInput

/**
 * The button editor for one layout. Drag a control to move it, drag the corner dot to resize it,
 * tap it to remap, rename or hide it. Nothing is sent to the laptop while you edit.
 * [onSave] gets the new list; [onCancel] keeps what was there.
 */
@Composable
fun ButtonEditor(
  layout: ControlLayout,
  initial: List<Element>,
  settings: SettingsStore,
  onSave: (List<Element>) -> Unit,
  onCancel: () -> Unit,
) {
  var elements by remember { mutableStateOf(initial) }
  var selectedId by remember { mutableStateOf<String?>(null) }
  var dirty by remember { mutableStateOf(false) }
  var showRemap by remember { mutableStateOf(false) }
  var showRename by remember { mutableStateOf(false) }
  var askReset by remember { mutableStateOf(false) }
  var askDiscard by remember { mutableStateOf(false) }
  // The controls drawn here press into this, never into the one that talks to the laptop.
  val dummy = remember { ControllerState() }

  val selected = elements.firstOrNull { it.id == selectedId }

  fun update(id: String, change: (Element) -> Element) {
    elements = elements.map { if (it.id == id) change(it).clamped() else it }
    dirty = true
  }

  fun tryCancel() {
    if (dirty) askDiscard = true else onCancel()
  }

  BackHandler { if (selectedId != null) selectedId = null else tryCancel() }

  Box(
    Modifier
      .fillMaxSize()
      .background(Color(0xFF0B0E13))
      // Swallows touches so nothing underneath gets pressed.
      .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
  ) {
    Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp)) {
      // Toolbar, the same height as the controller screen's top bar so the controls line up.
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxWidth().height(40.dp),
      ) {
        if (selected == null) {
          val hidden = elements.count { !it.visible }
          Text(
            "Edit ${layout.title}: drag to move, corner dot to resize, tap to change" +
              if (hidden > 0) " · $hidden hidden (faded)" else "",
            color = SoftText, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          TextButton(onClick = {
            val id = "added_${System.currentTimeMillis()}"
            elements = elements + Element(
              id, ElementKind.BUTTON, XInput.A.key, "A", 0.45f, 0.4f, 0.1f, 0.18f, added = true,
            )
            selectedId = id
            dirty = true
          }) { Text("+ Add button") }
          TextButton(onClick = { askReset = true }) { Text("Reset") }
          TextButton(onClick = { tryCancel() }) { Text("Cancel", color = Brake) }
          Button(onClick = { onSave(elements) }) { Text("Save") }
        } else {
          val what = when {
            selected.kind == ElementKind.STICK -> if (selected.rightStick) "Right stick" else "Left stick"
            selected.kind.remappable -> selected.xInput?.short ?: "?"
            else -> "steers"
          }
          Text(
            "${selected.label.ifBlank { selected.kind.title }} · $what" + if (!selected.visible) " · hidden" else "",
            color = ButtonDown, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
          )
          if (selected.kind.remappable) TextButton(onClick = { showRemap = true }) { Text("Remap") }
          if (selected.kind == ElementKind.BUTTON || selected.kind == ElementKind.PEDAL) {
            TextButton(onClick = { showRename = true }) { Text("Rename") }
          }
          TextButton(onClick = { update(selected.id) { scaled(it, 0.9f) } }) { Text("Smaller") }
          TextButton(onClick = { update(selected.id) { scaled(it, 1.1f) } }) { Text("Bigger") }
          if (selected.added) {
            TextButton(onClick = {
              elements = elements.filter { it.id != selected.id }
              selectedId = null
              dirty = true
            }) { Text("Delete", color = Brake) }
          } else {
            TextButton(onClick = { update(selected.id) { it.copy(visible = !it.visible) } }) {
              Text(if (selected.visible) "Hide" else "Show")
            }
          }
          OutlinedButton(onClick = { selectedId = null }) { Text("Done") }
        }
      }

      BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val density = LocalDensity.current
        val areaW = with(density) { maxWidth.toPx() }
        val areaH = with(density) { maxHeight.toPx() }
        val areaWNow by rememberUpdatedState(areaW)
        val areaHNow by rememberUpdatedState(areaH)

        // Grid lines every tenth, to help line things up. Tapping empty space unselects.
        Canvas(
          Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { selectedId = null } },
        ) {
          val line = Color(0xFF1A2029)
          for (i in 1..9) {
            drawLine(line, Offset(size.width * i / 10f, 0f), Offset(size.width * i / 10f, size.height), 1f)
            drawLine(line, Offset(0f, size.height * i / 10f), Offset(size.width, size.height * i / 10f), 1f)
          }
        }

        CustomLayoutView(
          layout = layout,
          elements = elements,
          state = dummy,
          settings = settings,
          tiltAngle = 0f,
          showHidden = true,
        ) { el ->
          val isSel = el.id == selectedId
          // Sits on top of the control and takes every touch, so the control itself never reacts.
          Box(
            Modifier
              .fillMaxSize()
              .border(if (isSel) 2.dp else 1.dp, if (isSel) ButtonDown else Color(0x66FFFFFF), RoundedCornerShape(10.dp))
              .pointerInput(el.id) {
                detectDragGestures(
                  onDragStart = { selectedId = el.id },
                ) { change, amount ->
                  change.consume()
                  update(el.id) { it.copy(x = it.x + amount.x / areaWNow, y = it.y + amount.y / areaHNow) }
                }
              }
              .pointerInput(el.id) { detectTapGestures { selectedId = el.id } },
          )
          if (isSel) {
            // Corner dot: drag to resize.
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
              Box(
                Modifier
                  .size(30.dp)
                  .pointerInput(el.id) {
                    detectDragGestures { change, amount ->
                      change.consume()
                      update(el.id) { it.copy(w = it.w + amount.x / areaWNow, h = it.h + amount.y / areaHNow) }
                    }
                  },
                contentAlignment = Alignment.Center,
              ) {
                Box(Modifier.size(18.dp).background(ButtonDown, CircleShape).border(2.dp, Color.White, CircleShape))
              }
            }
          }
        }
      }
    }
  }

  if (showRemap && selected != null) {
    RemapDialog(
      element = selected,
      onPick = { key ->
        update(selected.id) { el ->
          val old = el.xInput
          val new = XInput.of(key)
          // A label that just named the old input follows the new one (Y -> B).
          val label = if (old != null && new != null &&
            (el.label.equals(old.key, true) || el.label.equals(old.short, true))
          ) new.short else el.label
          el.copy(input = key, label = label)
        }
        showRemap = false
      },
      onDismiss = { showRemap = false },
    )
  }

  if (showRename && selected != null) {
    var text by remember(selected.id) { mutableStateOf(selected.label) }
    AlertDialog(
      onDismissRequest = { showRename = false },
      title = { Text("Button name") },
      text = {
        OutlinedTextField(
          value = text,
          onValueChange = { text = it.take(14) },
          singleLine = true,
          label = { Text("Shown on the button") },
        )
      },
      confirmButton = {
        Button(onClick = {
          update(selected.id) { it.copy(label = text.trim()) }
          showRename = false
        }) { Text("OK") }
      },
      dismissButton = { TextButton(onClick = { showRename = false }) { Text("Cancel") } },
    )
  }

  if (askReset) {
    AlertDialog(
      onDismissRequest = { askReset = false },
      title = { Text("Reset ${layout.title}?") },
      text = { Text("Puts every button of this layout back where it was at first, with its first job and name. Buttons you added are removed.") },
      confirmButton = {
        Button(onClick = {
          elements = DefaultLayouts.of(layout)
          selectedId = null
          dirty = true
          askReset = false
        }) { Text("Reset") }
      },
      dismissButton = { TextButton(onClick = { askReset = false }) { Text("Keep") } },
    )
  }

  if (askDiscard) {
    AlertDialog(
      onDismissRequest = { askDiscard = false },
      title = { Text("Leave without saving?") },
      text = { Text("Your changes to this layout will be lost.") },
      confirmButton = { Button(onClick = { askDiscard = false; onCancel() }) { Text("Leave") } },
      dismissButton = { TextButton(onClick = { askDiscard = false }) { Text("Keep editing") } },
    )
  }
}

/** Grows or shrinks a control around its middle. */
private fun scaled(el: Element, f: Float): Element {
  val nw = (el.w * f).coerceIn(Element.MIN_W, 1f)
  val nh = (el.h * f).coerceIn(Element.MIN_H, 1f)
  return el.copy(x = el.x + (el.w - nw) / 2f, y = el.y + (el.h - nh) / 2f, w = nw, h = nh)
}

/** Picks the Xbox input a button or pedal sends, or which stick a stick is. */
@Composable
private fun RemapDialog(element: Element, onPick: (String) -> Unit, onDismiss: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("What should \"${element.label.ifBlank { element.kind.title }}\" press?") },
    text = {
      Column(Modifier.verticalScroll(rememberScrollState())) {
        if (element.kind == ElementKind.STICK) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice("Left stick", element.input == "LSTICK", Modifier.weight(1f)) { onPick("LSTICK") }
            Choice("Right stick", element.input == "RSTICK", Modifier.weight(1f)) { onPick("RSTICK") }
          }
        } else {
          if (element.kind == ElementKind.PEDAL) {
            Text("Pedals feel best on LT or RT; on a button they press it while held.", fontSize = 12.sp, color = DimText)
            Spacer(Modifier.height(6.dp))
          }
          XInput.entries.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 3.dp)) {
              row.forEach { x ->
                Choice(x.title, element.input == x.key, Modifier.weight(1f)) { onPick(x.key) }
              }
              repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
private fun Choice(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
  Box(
    modifier
      .height(44.dp)
      .background(if (selected) ButtonDown else ButtonBg, RoundedCornerShape(10.dp))
      .border(1.dp, if (selected) ButtonDown else Edge, RoundedCornerShape(10.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 6.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
      color = if (selected) Color.Black else Color.White, fontWeight = FontWeight.Bold,
    )
  }
}
