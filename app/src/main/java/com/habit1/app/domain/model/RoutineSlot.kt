package com.habit1.app.domain.model

enum class RoutineSlot(val label: String, val sortOrder: Int) {
    MORNING("Morning", 0),
    AFTERNOON("Afternoon", 1),
    EVENING("Evening", 2),
    ANYTIME("Anytime", 3);

    companion object {
        fun fromString(value: String?): RoutineSlot {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: ANYTIME
        }
    }
}
