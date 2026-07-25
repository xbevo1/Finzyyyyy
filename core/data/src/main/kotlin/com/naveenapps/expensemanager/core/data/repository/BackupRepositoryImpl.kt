package com.naveenapps.expensemanager.core.data.repository

import android.content.Intent
import com.naveenapps.expensemanager.core.database.ExpenseManagerDatabase
import com.naveenapps.expensemanager.core.model.Resource
import com.naveenapps.expensemanager.core.repository.BackupRepository
import de.raphaelebner.roomdatabasebackup.core.RoomBackup

class BackupRepositoryImpl(
    private val roomBackup: RoomBackup,
    private val database: ExpenseManagerDatabase,
) : BackupRepository {

    override fun backupData(uri: String?): Resource<Boolean> {
        val password = uri?.takeIf { it.length >= 8 }
            ?: return Resource.Error(IllegalArgumentException("Backup password must contain at least 8 characters"))
        roomBackup
            .database(database)
            .enableLogDebug(false)
            .backupIsEncrypted(true)
            .customEncryptPassword(password)
            .backupLocation(RoomBackup.BACKUP_FILE_LOCATION_CUSTOM_DIALOG)
            .maxFileCount(5)
            .apply {
                onCompleteListener { success, _, _ ->
                    if (success) restartApp(Intent(context, LAUNCHER))
                }
            }
            .backup()
        return Resource.Success(true)
    }

    override fun restoreData(uri: String?): Resource<Boolean> {
        val password = uri?.takeIf { it.length >= 8 }
            ?: return Resource.Error(IllegalArgumentException("Backup password must contain at least 8 characters"))
        roomBackup
            .database(database)
            .enableLogDebug(false)
            .backupIsEncrypted(true)
            .customEncryptPassword(password)
            .backupLocation(RoomBackup.BACKUP_FILE_LOCATION_CUSTOM_DIALOG)
            .apply {
                onCompleteListener { success, _, _ ->
                    if (success) restartApp(Intent(context, LAUNCHER))
                }
            }
            .restore()
        return Resource.Success(true)
    }

    companion object {
        private val LAUNCHER = Class.forName("com.naveenapps.expensemanager.MainActivity")
    }
}
