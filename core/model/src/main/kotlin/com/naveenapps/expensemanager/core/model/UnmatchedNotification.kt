package com.naveenapps.expensemanager.core.model

import java.util.Date

/** A bank message no parser understood. */
data class UnmatchedNotification(
    val id: String,
    val bankId: String?,
    val sourcePackage: String,
    val sender: String?,
    val text: String,
    val postedAt: Date,
)
