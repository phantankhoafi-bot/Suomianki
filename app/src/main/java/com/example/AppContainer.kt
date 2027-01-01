package com.example

import android.content.Context
import com.example.data.ai.GeminiDictionaryService
import com.example.data.backup.BackupExportManager
import com.example.data.cloud.CloudFirestoreRepository
import com.example.data.cloud.CloudSyncManager
import com.example.data.importer.BatchImportManager
import com.example.data.local.SuomiKorttiDatabase
import com.example.data.offline.OfflineLookupQueueManager
import com.example.data.preferences.SettingsDataStore
import com.example.data.repository.VocabRepository
import com.example.util.FinnishTtsManager
import com.example.util.NetworkMonitor

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: SuomiKorttiDatabase by lazy {
        SuomiKorttiDatabase.getInstance(appContext)
    }

    val settingsDataStore: SettingsDataStore by lazy {
        SettingsDataStore(appContext)
    }

    val vocabRepository: VocabRepository by lazy {
        VocabRepository(
            deckDao = database.deckDao(),
            cardDao = database.cardDao(),
            reviewLogDao = database.reviewLogDao()
        )
    }

    val geminiDictionaryService: GeminiDictionaryService by lazy {
        GeminiDictionaryService(lookupCacheDao = database.lookupCacheDao())
    }

    val batchImportManager: BatchImportManager by lazy {
        BatchImportManager(
            importJobDao = database.importJobDao(),
            offlineQueueDao = database.offlineQueueDao(),
            vocabRepository = vocabRepository,
            lookupGateway = geminiDictionaryService
        )
    }

    val backupExportManager: BackupExportManager by lazy {
        BackupExportManager(database = database)
    }

    val offlineLookupQueueManager: OfflineLookupQueueManager by lazy {
        OfflineLookupQueueManager(
            offlineQueueDao = database.offlineQueueDao(),
            vocabRepository = vocabRepository,
            lookupGateway = geminiDictionaryService
        )
    }

    val cloudFirestoreRepository: CloudFirestoreRepository by lazy {
        CloudFirestoreRepository(appContext)
    }

    val cloudSyncManager: CloudSyncManager by lazy {
        CloudSyncManager(
            database = database,
            settingsStore = settingsDataStore,
            cloudGatewayProvider = { cloudFirestoreRepository }
        )
    }

    val networkMonitor: NetworkMonitor by lazy {
        NetworkMonitor(appContext)
    }

    val ttsManager: FinnishTtsManager by lazy {
        FinnishTtsManager(appContext)
    }
}
