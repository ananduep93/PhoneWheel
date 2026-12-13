package com.anandu.phonewheel.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anandu.phonewheel.ControllerState
import com.anandu.phonewheel.Haptics
import com.anandu.phonewheel.Protocol.Btn
import com.anandu.phonewheel.SettingsStore

/**
 * A full Xbox controller: left stick and D-pad on the left, A B X Y and the right stick on the
 * right, bumpers and triggers along the top, View / Xbox / Menu and the stick clicks in the middle.
 * For FIFA / EA SPORTS FC and any game that uses a normal controller.
 */
@Composable
fun GamepadLayout(state: ControllerState, haptics: Haptics, settings: SettingsStore, modifier: Modifier = Modifier) {
  val floating = settings.floatingSticks
  val dead = settings.stickDeadZone
  Row(modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    // Left hand
    Column(Modifier.weight(0.39f).fillMaxHeight()) {
      Row(Modifier.fillMaxWidth().height(54.dp)) {
        PedalButton("LT", Color(0xFF8E9AAF), { state.lt = it }, haptics, Modifier.weight(1f).fillMaxHeight(), textSize = 16.sp, corner = 14.dp)
        HoldButton("LB", "", Btn.LB, state, haptics, Modifier.weight(1f).fillMaxHeight())
      }
      Row(Modifier.fillMaxWidth().weight(1f)) {
        Joystick(
          "Left stick", floating, dead, { x, y -> state.lx = x; state.ly = y }, haptics,
          Modifier.weight(1.2f).fillMaxHeight(),
        )
        Column(Modifier.weight(0.8f).fillMaxHeight()) {
          Spacer(Modifier.weight(0.35f))
          DPad(state, haptics, Modifier.weight(1f).fillMaxWidth())
          Spacer(Modifier.weight(0.1f))
        }
      }
    }

    // Middle: system buttons
    Column(Modifier.weight(0.22f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Row(Modifier.fillMaxWidth().height(50.dp)) {
        HoldButton("View", "", Btn.BACK, state, haptics, Modifier.weight(1f).fillMaxHeight())
        HoldButton("Menu", "", Btn.START, state, haptics, Modifier.weight(1f).fillMaxHeight())
      }
      HoldButton(
        "Xbox", "Guide", Btn.GUIDE, state, haptics, Modifier.fillMaxWidth().height(54.dp),
        shape = RoundedCornerShape(27.dp), accent = XboxA,
      )
      Spacer(Modifier.weight(1f))
      Row(Modifier.fillMaxWidth().height(58.dp)) {
        HoldButton("L3", "L-stick", Btn.LS, state, haptics, Modifier.weight(1f).fillMaxHeight())
        HoldButton("R3", "R-stick", Btn.RS, state, haptics, Modifier.weight(1f).fillMaxHeight())
      }
      Spacer(Modifier.height(4.dp))
    }

    // Right hand
    Column(Modifier.weight(0.39f).fillMaxHeight()) {
      Row(Modifier.fillMaxWidth().height(54.dp)) {
        HoldButton("RB", "", Btn.RB, state, haptics, Modifier.weight(1f).fillMaxHeight())
        PedalButton("RT", Color(0xFF8E9AAF), { state.rt = it }, haptics, Modifier.weight(1f).fillMaxHeight(), textSize = 16.sp, corner = 14.dp)
      }
      Row(Modifier.fillMaxWidth().weight(1f)) {
        Column(Modifier.weight(0.85f).fillMaxHeight()) {
          Spacer(Modifier.weight(0.25f))
          Joystick(
            "Right stick", floating, dead, { x, y -> state.rx = x; state.ry = y }, haptics,
            Modifier.weight(1f).fillMaxWidth(),
          )
        }
        Spacer(Modifier.width(4.dp))
        FaceButtons(state, haptics, Modifier.weight(1.15f).fillMaxHeight())
      }
    }
  }
}
