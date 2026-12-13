package com.example.grounding.core.designsystem

import androidx.annotation.StringRes
import com.example.grounding.core.model.GroundingProfile

/** Shared string resource lookup for [GroundingProfile] display across feature screens. */
@StringRes
fun GroundingProfile.displayNameRes(): Int =
    when (this) {
        GroundingProfile.QUICK -> R.string.designsystem_profile_quick_name
        GroundingProfile.STANDARD -> R.string.designsystem_profile_standard_name
        GroundingProfile.GENTLE -> R.string.designsystem_profile_gentle_name
        GroundingProfile.VOICE_FREE -> R.string.designsystem_profile_voice_free_name
        GroundingProfile.EXTERNAL_FOCUS -> R.string.designsystem_profile_external_focus_name
        GroundingProfile.SILENT -> R.string.designsystem_profile_silent_name
        GroundingProfile.AMBIENT -> R.string.designsystem_profile_ambient_name
    }

@StringRes
fun GroundingProfile.durationLabelRes(): Int =
    when (this) {
        GroundingProfile.QUICK -> R.string.designsystem_profile_quick_duration
        GroundingProfile.STANDARD -> R.string.designsystem_profile_standard_duration
        GroundingProfile.GENTLE -> R.string.designsystem_profile_gentle_duration
        GroundingProfile.VOICE_FREE -> R.string.designsystem_profile_voice_free_duration
        GroundingProfile.EXTERNAL_FOCUS -> R.string.designsystem_profile_external_focus_duration
        GroundingProfile.SILENT -> R.string.designsystem_profile_silent_duration
        GroundingProfile.AMBIENT -> R.string.designsystem_profile_ambient_duration
    }

@StringRes
fun GroundingProfile.descriptionRes(): Int =
    when (this) {
        GroundingProfile.QUICK -> R.string.designsystem_profile_quick_description
        GroundingProfile.STANDARD -> R.string.designsystem_profile_standard_description
        GroundingProfile.GENTLE -> R.string.designsystem_profile_gentle_description
        GroundingProfile.VOICE_FREE -> R.string.designsystem_profile_voice_free_description
        GroundingProfile.EXTERNAL_FOCUS -> R.string.designsystem_profile_external_focus_description
        GroundingProfile.SILENT -> R.string.designsystem_profile_silent_description
        GroundingProfile.AMBIENT -> R.string.designsystem_profile_ambient_description
    }
