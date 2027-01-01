package us.nineworlds.serenity.domain.model

data class TrackOption(val id: String, val language: String = "", val label: String = "", val isSelected: Boolean = false, val groupIndex: Int = 0, val trackIndex: Int = 0)
