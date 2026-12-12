package com.example

import android.app.Application
import android.content.Context
import com.example.studio.data.StudioDatabase
import com.example.studio.data.StudioFileManager
import com.example.studio.data.StudioRepository
import com.example.studio.data.StudioSettingsStore
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class TeachingStudioApplication : Application() {

    lateinit var database: StudioDatabase
        private set
    lateinit var repository: StudioRepository
        private set
    lateinit var settingsStore: StudioSettingsStore
        private set
    lateinit var fileManager: StudioFileManager
        private set

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
        database = StudioDatabase.getInstance(this)
        repository = StudioRepository(database)
        settingsStore = StudioSettingsStore(this)
        fileManager = StudioFileManager(this)
    }

    companion object {
        fun from(context: Context): TeachingStudioApplication {
            return context.applicationContext as TeachingStudioApplication
        }
    }
}
