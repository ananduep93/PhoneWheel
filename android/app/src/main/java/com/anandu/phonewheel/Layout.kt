package com.anandu.phonewheel

/** The control layouts you can pick on the phone. The id is sent to the laptop so the helper can show it. */
enum class ControlLayout(val id: Int, val title: String, val blurb: String, val racing: Boolean) {
  GAMEPAD(1, "Controller", "Full Xbox pad: two sticks, D-pad, A B X Y, bumpers, triggers. For FIFA / FC and most games.", false),
  TILT(2, "Tilt", "Turn the phone like a wheel. Gas and brake buttons at your thumbs.", true),
  WHEEL(3, "Wheel", "Drag an on-screen steering wheel with your left thumb.", true),
  ARROWS(4, "Arrows", "Left and right buttons, like most mobile racing games.", true),
  SLIDER(5, "Slide", "Slide your finger along a bar to steer.", true);

  companion object {
    fun fromId(id: Int): ControlLayout? = entries.firstOrNull { it.id == id }
    val racingLayouts: List<ControlLayout> get() = entries.filter { it.racing }
  }
}
