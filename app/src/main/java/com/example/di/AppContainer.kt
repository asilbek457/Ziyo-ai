package com.example.di

import android.content.Context
import com.example.R
import com.example.data.ai.GeminiAiService
import com.example.data.repository.ZiyoRepository
import com.google.firebase.firestore.FirebaseFirestore

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    // Deferred so MainActivity's first frame commits well within SurfaceSyncGroup's 1000ms window.
    private val firestore: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(
            appContext.getString(R.string.firestore_database_id)
        )
    }

    val repository: ZiyoRepository by lazy {
        ZiyoRepository(
            context = appContext,
            dbProvider = { firestore }
        )
    }

    val aiService: GeminiAiService by lazy {
        GeminiAiService()
    }
}
