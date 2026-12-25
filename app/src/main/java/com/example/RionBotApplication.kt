package com.example

import android.app.Application
import com.example.agent.DeviceActionExecutor
import com.example.data.ai.AgentOrchestrator
import com.example.data.ai.AiRepository
import com.example.data.ai.DefaultAiRepository
import com.example.data.db.RionDatabase
import com.example.data.db.RionRepository
import com.example.data.prefs.AgentPreferences
import com.example.data.prefs.KeyCipher

class AppContainer(application: Application) {
    private val keyCipher = KeyCipher()
    private val database = RionDatabase.getInstance(application)
    val repository = RionRepository(database.rionDao(), keyCipher)
    val preferences = AgentPreferences(application)
    val actionExecutor = DeviceActionExecutor(application, repository)
    val aiRepository: AiRepository = DefaultAiRepository()
    val orchestrator = AgentOrchestrator(repository, aiRepository, actionExecutor)
}

class RionBotApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
