package com.example

import android.app.Application
import com.example.core.IsoBinaryParser
import com.example.core.PatchEngine
import com.example.data.local.AppDatabase
import com.example.data.local.StudioPreferences
import com.example.data.repository.StudioRepository

class AppContainer(application: Application) {
    val database: AppDatabase = AppDatabase.getInstance(application)
    val preferences: StudioPreferences = StudioPreferences(application)
    val isoParser: IsoBinaryParser = IsoBinaryParser(application.contentResolver)
    val patchEngine: PatchEngine = PatchEngine(application.contentResolver, isoParser)
    val repository: StudioRepository = StudioRepository(
        contentResolver = application.contentResolver,
        database = database,
        preferences = preferences,
        parser = isoParser,
        patchEngine = patchEngine
    )
}
