package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.model.Candidate
import com.example.model.Content
import com.example.model.GenerateContentRequest
import com.example.model.GenerateContentResponse
import com.example.model.Part
import com.example.network.RetrofitClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatMessage(
    val role: String,
    val text: String,
    val isError: Boolean = false
)

class StudyAssistantViewModel : ViewModel() {
    private val _messages = MutableStateFlow<List<ChatMessage>>(
        listOf(ChatMessage("model", "Hello! I am your AI Study Assistant. What topic would you like to learn about today?"))
    )
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading = _isLoading.asStateFlow()

    fun sendMessage(userText: String) {
        if (userText.isBlank()) return

        val userMessage = ChatMessage("user", userText)
        _messages.update { it + userMessage }
        _isLoading.value = true

        viewModelScope.launch {
            try {
                val apiKey = BuildConfig.GEMINI_API_KEY
                
                val contents = _messages.value.filter { !it.isError }.map { msg ->
                    Content(
                        role = if (msg.role == "user") "user" else "model",
                        parts = listOf(Part(text = msg.text))
                    )
                }

                val request = GenerateContentRequest(
                    contents = contents,
                    systemInstruction = Content(
                        parts = listOf(Part("You are an expert AI Study Assistant. Help the user learn concepts, explain things clearly and concisely, verify their knowledge through questions, and encourage them. Use markdown formatting where helpful."))
                    )
                )

                val response = RetrofitClient.service.generateContent(apiKey, request)
                val modelText = response.candidates.firstOrNull()?.content?.parts?.firstOrNull()?.text ?: "No response from AI."
                
                _messages.update { it + ChatMessage("model", modelText) }
            } catch (e: Exception) {
                _messages.update { it + ChatMessage("model", "Error: ${e.message}", isError = true) }
            } finally {
                _isLoading.value = false
            }
        }
    }
}
