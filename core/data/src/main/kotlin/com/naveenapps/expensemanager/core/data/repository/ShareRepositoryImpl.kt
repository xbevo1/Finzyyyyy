package com.naveenapps.expensemanager.core.data.repository

import android.content.Context
import com.naveenapps.expensemanager.core.common.utils.openAppSettings
import com.naveenapps.expensemanager.core.common.utils.openEmailOption
import com.naveenapps.expensemanager.core.common.utils.openEmailToOption
import com.naveenapps.expensemanager.core.common.utils.openPrintOption
import com.naveenapps.expensemanager.core.common.utils.openRateUs
import com.naveenapps.expensemanager.core.common.utils.openShareOption
import com.naveenapps.expensemanager.core.common.utils.openWebPage
import com.naveenapps.expensemanager.core.repository.AppLinksRepository
import com.naveenapps.expensemanager.core.repository.ShareRepository
import java.io.File

class ShareRepositoryImpl(
    val context: Context,
    private val appLinksRepository: AppLinksRepository
) : ShareRepository {

    override fun sendEmail(file: File?) {
        file?.let {
            context.openEmailOption(it)
        } ?: run {
            openEmailToOption(context, appLinksRepository.getFeedbackEmail())
        }
    }

    override fun share(file: File?) {
        file?.let {
            context.openShareOption(it)
        }
    }

    override fun print(file: File?) {
        file?.let {
            context.openPrintOption(it)
        }
    }

    override fun openRateUs() {
        context.openRateUs()
    }

    override fun openPrivacy() {
        context.openWebPage(appLinksRepository.getPrivacyURL())
    }

    override fun openTerms() {
        context.openWebPage(appLinksRepository.getTermsURL())
    }

    override fun openAboutUs() {
        context.openWebPage(appLinksRepository.getAboutUsURL())
    }

    override fun openGithub() {
        context.openWebPage(appLinksRepository.getGithubURL())
    }

    override fun openInstagram() {
        context.openWebPage(appLinksRepository.getInstagramURL())
    }

    override fun openTwitter() {
        context.openWebPage(appLinksRepository.getTwitterURL())
    }

    override fun openAppSettings() {
        context.openAppSettings()
    }
}