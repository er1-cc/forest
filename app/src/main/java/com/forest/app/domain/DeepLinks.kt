package com.forest.app.domain

import android.content.Intent

data class ForestDeepLink(
    val dest: String,
    val id: Long? = null,
    val holidayId: String? = null,
    val date: String? = null
)

object DeepLinks {
    const val DAY = "day"
    const val EVENT = "event"
    const val TASK = "task"
    const val HOLIDAY = "holiday"
    const val AGENDA = "agenda"
    const val NEW_EVENT = "new_event"
    const val NEW_TASK = "new_task"
    const val NEW_NOTE = "new_note"

    private const val EXTRA_DEST = "forest.dest"
    private const val EXTRA_ID = "forest.id"
    private const val EXTRA_HOLIDAY_ID = "forest.holiday_id"
    private const val EXTRA_DATE = "forest.date"

    fun writeTo(intent: Intent, link: ForestDeepLink) {
        intent.putExtra(EXTRA_DEST, link.dest)
        link.id?.let { intent.putExtra(EXTRA_ID, it) }
        link.holidayId?.let { intent.putExtra(EXTRA_HOLIDAY_ID, it) }
        link.date?.let { intent.putExtra(EXTRA_DATE, it) }
    }

    fun fromIntent(intent: Intent?): ForestDeepLink? {
        val dest = intent?.getStringExtra(EXTRA_DEST) ?: return null
        val id = intent.getLongExtra(EXTRA_ID, -1L).takeIf { it >= 0L }
        val holidayId = intent.getStringExtra(EXTRA_HOLIDAY_ID)
        val date = intent.getStringExtra(EXTRA_DATE)
        return ForestDeepLink(dest = dest, id = id, holidayId = holidayId, date = date)
    }

    fun day(date: java.time.LocalDate): ForestDeepLink = ForestDeepLink(dest = DAY, date = date.toString())

    fun agenda(): ForestDeepLink = ForestDeepLink(dest = AGENDA)

    fun newTask(): ForestDeepLink = ForestDeepLink(dest = NEW_TASK)

    fun newNote(): ForestDeepLink = ForestDeepLink(dest = NEW_NOTE)

    fun newEvent(): ForestDeepLink = ForestDeepLink(dest = NEW_EVENT)
}
