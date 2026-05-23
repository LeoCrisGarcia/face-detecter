package com.example.facedetector.viewmodel

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.facedetector.data.FaceDatabase
import com.example.facedetector.data.FaceEntity
import com.example.facedetector.data.FaceRepository
import com.example.facedetector.ml.FaceRecognitionProcessor
import com.example.facedetector.utils.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RegisterViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: FaceRepository

    private val faceProcessor = FaceRecognitionProcessor()

    private val _uiState = MutableStateFlow<RegisterUiState>(RegisterUiState.Initial)
    val uiState: StateFlow<RegisterUiState> = _uiState.asStateFlow()

    private val _capturedBitmap = MutableStateFlow<Bitmap?>(null)
    val capturedBitmap: StateFlow<Bitmap?> = _capturedBitmap.asStateFlow()

    init {
        val faceDao = FaceDatabase.getDatabase(application).faceDao()
        repository = FaceRepository(faceDao)
    }

    fun setCapturedImage(bitmap: Bitmap) {
        _capturedBitmap.value = bitmap
    }

    fun registerFace(dni: String, nombre: String, bitmap: Bitmap) {
        viewModelScope.launch {
            _uiState.value = RegisterUiState.Loading

            try {
                if (!isValidDni(dni)) {
                    _uiState.value = RegisterUiState.Error("El DNI debe tener exactamente 8 dígitos")
                    return@launch
                }

                if (nombre.isBlank()) {
                    _uiState.value = RegisterUiState.Error("El nombre no puede estar vacío")
                    return@launch
                }

                if (repository.isDniRegistered(dni)) {
                    _uiState.value = RegisterUiState.Error("El DNI $dni ya está registrado")
                    return@launch
                }

                val faces = faceProcessor.detectFaces(bitmap)

                if (faces.isEmpty()) {
                    _uiState.value = RegisterUiState.Error("No se detectó ningún rostro en la imagen")
                    return@launch
                }

                if (faces.size > 1) {
                    _uiState.value = RegisterUiState.Error("Se detectaron múltiples rostros. Asegúrate de capturar solo un rostro")
                    return@launch
                }

                val face = faces[0]

                val (isQualityOk, qualityMessage) = faceProcessor.validateFaceQuality(face, bitmap)
                if (!isQualityOk) {
                    _uiState.value = RegisterUiState.Error(qualityMessage)
                    return@launch
                }

                val embedding = withContext(Dispatchers.Default) {
                    faceProcessor.extractFaceEmbedding(face, bitmap)
                }

                val scaledBitmap = ImageUtils.scaleBitmap(bitmap)
                val imageBytes = ImageUtils.bitmapToByteArray(scaledBitmap)
                val embeddingBytes = ImageUtils.floatArrayToByteArray(embedding)

                val faceEntity = FaceEntity(
                    dni = dni,
                    nombre = nombre,
                    imagenBytes = imageBytes,
                    faceEmbedding = embeddingBytes
                )

                val result = repository.insertFace(faceEntity)

                result.fold(
                    onSuccess = {
                        _uiState.value = RegisterUiState.Success("Rostro registrado exitosamente")
                    },
                    onFailure = { error ->
                        _uiState.value = RegisterUiState.Error(error.message ?: "Error al registrar")
                    }
                )

            } catch (e: Exception) {
                _uiState.value = RegisterUiState.Error("Error: ${e.message}")
            }
        }
    }

    private fun isValidDni(dni: String): Boolean {
        return dni.matches(Regex("^\\d{8}$"))
    }

    fun resetState() {
        _uiState.value = RegisterUiState.Initial
        _capturedBitmap.value = null
    }

    override fun onCleared() {
        super.onCleared()
        faceProcessor.release()
    }
}

sealed class RegisterUiState {
    object Initial : RegisterUiState()
    object Loading : RegisterUiState()
    data class Success(val message: String) : RegisterUiState()
    data class Error(val message: String) : RegisterUiState()
}
