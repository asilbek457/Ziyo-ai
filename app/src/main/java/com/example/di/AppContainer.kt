package com.example.di

import android.content.Context
import com.example.R
import com.example.data.ai.GeminiAiService
import com.example.data.repository.ZiyoRepository
import com.google.firebase.firestore.FirebaseFirestore

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id)
    )
    val repository: ZiyoRepository = ZiyoRepository(
        context = appContext,
        db = firestore
    )
    val aiService: GeminiAiService = GeminiAiService()
}
