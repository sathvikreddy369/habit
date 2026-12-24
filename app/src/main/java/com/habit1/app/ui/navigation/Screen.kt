package com.habit1.app.ui.navigation

/**
 * Lightweight, deterministic screen destinations for the application.
 */
sealed interface Screen {
    data object Today : Screen
    data object Focus : Screen
    data object Events : Screen
    data object HabitList : Screen
    data class HabitForm(val habitId: String? = null, val templateId: String? = null) : Screen
    data object HabitTemplates : Screen
    data object Analytics : Screen
    data object History : Screen
    data class HabitHistory(val habitId: String) : Screen
    data object Settings : Screen
    data object CustomReminders : Screen
    data object Revisions : Screen
}
