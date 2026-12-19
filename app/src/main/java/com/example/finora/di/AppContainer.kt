package com.example.finora.di

import android.content.Context
import com.example.finora.data.backup.BackupManager
import com.example.finora.data.local.FinoraDatabase
import com.example.finora.data.repository.FinoraRepository
import com.example.finora.data.security.SecurityManager
import com.example.finora.data.storage.MediaStorageHelper

/**
 * Simple manual dependency injection container for FINORA.
 */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val database: FinoraDatabase = FinoraDatabase.getInstance(appContext)
    val mediaStorage: MediaStorageHelper = MediaStorageHelper(appContext)
    val repository: FinoraRepository = FinoraRepository(database, mediaStorage)
    val securityManager: SecurityManager = SecurityManager()
    val backupManager: BackupManager = BackupManager(database, mediaStorage)
}
