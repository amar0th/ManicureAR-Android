package com.viktoriastoycheva.manicurear.models

import com.google.gson.annotations.SerializedName
import java.time.LocalDateTime

data class AvailableSlotResponse(
    @SerializedName("manicuristId") val manicuristId: Long,
    @SerializedName("date") val date: String,
    @SerializedName("serviceDurationMinutes") val serviceDurationMinutes: Int,
    @SerializedName("slots") val slots: List<Slot>
)

data class Slot(
    @SerializedName("startTime") val startTime: LocalDateTime,
    @SerializedName("endTime") val endTime: LocalDateTime
)
