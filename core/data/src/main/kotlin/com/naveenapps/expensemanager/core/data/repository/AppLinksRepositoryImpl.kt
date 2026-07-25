package com.naveenapps.expensemanager.core.data.repository

import com.naveenapps.expensemanager.core.repository.AppLinksRepository

/** Static strings only. Opening a link is an explicit user action handled by the system browser. */
class AppLinksRepositoryImpl : AppLinksRepository {
    override fun getPrivacyURL(): String = "https://github.com/nkuppan/expense-manager/blob/main/README.md"
    override fun getTermsURL(): String = "https://github.com/nkuppan/expense-manager/blob/main/LICENSE"
    override fun getAboutUsURL(): String = "https://github.com/nkuppan/expense-manager"
    override fun getGithubURL(): String = "https://github.com/nkuppan/expense-manager"
    override fun getInstagramURL(): String = "https://www.instagram.com/naveenkumar_kup"
    override fun getTwitterURL(): String = "https://www.twitter.com/naveenkumarn27"
    override fun getFeedbackEmail(): String = "naveenkumar@naveenapps.com"
}
