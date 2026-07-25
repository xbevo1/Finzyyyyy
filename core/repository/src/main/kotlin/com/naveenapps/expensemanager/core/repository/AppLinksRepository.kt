package com.naveenapps.expensemanager.core.repository

/** Static, user-initiated support links. This repository performs no network requests itself. */
interface AppLinksRepository {
    fun getPrivacyURL(): String
    fun getTermsURL(): String
    fun getAboutUsURL(): String
    fun getGithubURL(): String
    fun getInstagramURL(): String
    fun getTwitterURL(): String
    fun getFeedbackEmail(): String
}
