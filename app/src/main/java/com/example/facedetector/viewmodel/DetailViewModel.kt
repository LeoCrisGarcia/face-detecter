package com.example.facedetector.viewmodel

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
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

class DetailViewModel(
    application: Application,
    private val dni: String
) : AndroidViewModel(application) {

    private val repository: FaceRepository

    private val faceProcessor = FaceRecognitionProcessor()

    companion object {
        const val SIMILARITY_THRESHOLD = 0.70f
    }

    private val _uiState = MutableStateFlow<DetailUiState>(DetailUiState.Initial)
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    private val _currentFace = MutableStateFlow<FaceEntity?>(null)
    val currentFace: StateFlow<FaceEntity?> = _currentFace.asStateFlow()

    private val _newCapturedBitmap = MutableStateFlow<Bitmap?>(null)
    val newCapturedBitmap: StateFlow<Bitmap?> = _newCapturedBitmap.asStateFlow()

    init {
        val faceDao = FaceDatabase.getDatabase(application).faceDao()
        repository = FaceRepository(faceDao)
        loadFace()
    }

    private fun loadFace() {
        viewModelScope.launch {
            val face = repository.getFaceByDni(dni)
            _currentFace.value = face
        }
    }

    fun setCapturedImage(bitmap: Bitmap) {
        _newCapturedBitmap.value = bitmap
        _uiState.value = DetailUiState.Initial
    }

    fun cancelPhotoUpdate() {
        _newCapturedBitmap.value = null
        _uiState.value = DetailUiState.Initial
    }

    fun updatePhoto() {
        viewModelScope.launch {
            _uiState.value = DetailUiState.Loading

            try {
                val currentFaceEntity = _currentFace.value
                val newBitmap = _newCapturedBitmap.value

                if (currentFaceEntity == null || newBitmap == null) {
                    _uiState.value = DetailUiState.Error("Error: No se encontró la información necesaria")
                    return@launch
                }

                val faces = faceProcessor.detectFaces(newBitmap)

                if (faces.isEmpty()) {
                    _uiState.value = DetailUiState.Error("No se detectó ningún rostro en la nueva imagen")
                    return@launch
                }

                if (faces.size > 1) {
                    _uiState.value = DetailUiState.Error("Se detectaron múltiples rostros. Captura solo un rostro")
                    return@launch
                }

                val face = faces[0]

                val newEmbedding = withContext(Dispatchers.Default) {
                    faceProcessor.extractFaceEmbedding(face, newBitmap)
                }

                val currentEmbedding = ImageUtils.byteArrayToFloatArray(currentFaceEntity.faceEmbedding)

                val similarity = faceProcessor.calculateSimilarity(newEmbedding, currentEmbedding)

                if (similarity < SIMILARITY_THRESHOLD) {
                    _uiState.value = DetailUiState.Error(
                        "La nueva foto no es suficientemente similar a la registrada. " +
                        "Similitud: ${String.format("%.1f", similarity * 100)}% (mínimo requerido: ${(SIMILARITY_THRESHOLD * 100).toInt()}%)"
                    )
                    return@launch
                }

                val scaledBitmap = ImageUtils.scaleBitmap(newBitmap)
                val newImageBytes = ImageUtils.bitmapToByteArray(scaledBitmap)
                val newEmbeddingBytes = ImageUtils.floatArrayToByteArray(newEmbedding)

                val updatedFace = currentFaceEntity.copy(
                    imagenBytes = newImageBytes,
                    faceEmbedding = newEmbeddingBytes,
                    timestamp = System.currentTimeMillis()
                )

                repository.deleteFaceByDni(dni)
                val result = repository.insertFace(updatedFace)

                result.fold(
                    onSuccess = {
                        _currentFace.value = updatedFace
                        _newCapturedBitmap.value = null
                        _uiState.value = DetailUiState.Success(
                            "Foto actualizada exitosamente. Similitud: ${String.format("%.1f", similarity * 100)}%"
                        )
                    },
                    onFailure = { error ->
                        _uiState.value = DetailUiState.Error(error.message ?: "Error al actualizar")
                    }
                )

            } catch (e: Exception) {
                _uiState.value = DetailUiState.Error("Error: ${e.message}")
            }
        }
    }

    fun deleteFace() {
        viewModelScope.launch {
            try {
                repository.deleteFaceByDni(dni)
                _uiState.value = DetailUiState.Deleted
            } catch (e: Exception) {
                _uiState.value = DetailUiState.Error("Error al eliminar: ${e.message}")
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        faceProcessor.release()
    }

    class Factory(private val dni: String) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(DetailViewModel::class.java)) {
                val application = try {
                    Class.forName("android.app.ActivityThread")
                        .getMethod("currentApplication")
                        .invoke(null) as Application
                } catch (e: Exception) {
                    throw IllegalStateException("Cannot get Application context")
                }
                return DetailViewModel(application, dni) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}

sealed class DetailUiState {
    object Initial : DetailUiState()
    object Loading : DetailUiState()
    data class Success(val message: String) : DetailUiState()
    data class Error(val message: String) : DetailUiState()
    object Deleted : DetailUiState()
}
