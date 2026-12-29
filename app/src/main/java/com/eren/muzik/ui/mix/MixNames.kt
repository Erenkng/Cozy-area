package com.eren.muzik.ui.mix

import com.eren.muzik.R
import com.eren.muzik.mix.MixStyle

val MixStyle.label: Int
    get() = when (this) {
        MixStyle.BLEND -> R.string.style_blend
        MixStyle.WASH -> R.string.style_wash
        MixStyle.JET -> R.string.style_jet
        MixStyle.SINK -> R.string.style_sink
        MixStyle.LOOP -> R.string.style_loop
        MixStyle.MASH -> R.string.style_mash
        MixStyle.SOFT -> R.string.style_soft
        MixStyle.FADE -> R.string.style_fade
        MixStyle.ECHO -> R.string.style_echo
        MixStyle.ROLL -> R.string.style_roll
        MixStyle.BRAKE -> R.string.style_brake
        MixStyle.REVERB -> R.string.style_reverb
        MixStyle.RISE -> R.string.style_rise
        MixStyle.GATE -> R.string.style_gate
        MixStyle.SPIN -> R.string.style_spin
    }

val MixStyle.about: Int
    get() = when (this) {
        MixStyle.BLEND -> R.string.style_blend_about
        MixStyle.WASH -> R.string.style_wash_about
        MixStyle.JET -> R.string.style_jet_about
        MixStyle.SINK -> R.string.style_sink_about
        MixStyle.LOOP -> R.string.style_loop_about
        MixStyle.MASH -> R.string.style_mash_about
        MixStyle.SOFT -> R.string.style_soft_about
        MixStyle.FADE -> R.string.style_fade_about
        MixStyle.ECHO -> R.string.style_echo_about
        MixStyle.ROLL -> R.string.style_roll_about
        MixStyle.BRAKE -> R.string.style_brake_about
        MixStyle.REVERB -> R.string.style_reverb_about
        MixStyle.RISE -> R.string.style_rise_about
        MixStyle.GATE -> R.string.style_gate_about
        MixStyle.SPIN -> R.string.style_spin_about
    }
