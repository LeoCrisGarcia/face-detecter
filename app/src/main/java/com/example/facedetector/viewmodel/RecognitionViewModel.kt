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

class RecognitionViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: FaceRepository

    private val faceProcessor = FaceRecognitionProcessor()

    companion object {
        const val SIMILARITY_THRESHOLD = 0.65f
        const val MIN_SEPARATION_MARGIN = 0.05f
    }

    private val _uiState = MutableStateFlow<RecognitionUiState>(RecognitionUiState.Initial)
    val uiState: StateFlow<RecognitionUiState> = _uiState.asStateFlow()

    private val _capturedBitmap = MutableStateFlow<Bitmap?>(null)
    val capturedBitmap: StateFlow<Bitmap?> = _capturedBitmap.asStateFlow()

    init {
        val faceDao = FaceDatabase.getDatabase(application).faceDao()
        repository = FaceRepository(faceDao)
    }

    fun setCapturedImage(bitmap: Bitmap) {
        _capturedBitmap.value = bitmap
    }

    fun recognizeFace(bitmap: Bitmap) {
        viewModelScope.launch {
            _uiState.value = RecognitionUiState.Loading

            try {
                val faces = faceProcessor.detectFaces(bitmap)

                if (faces.isEmpty()) {
                    _uiState.value = RecognitionUiState.NotFound("No se detectó ningún rostro en la imagen")
                    return@launch
                }

                if (faces.size > 1) {
                    _uiState.value = RecognitionUiState.NotFound("Se detectaron múltiples rostros. Intenta capturar solo un rostro")
                    return@launch
                }

                val face = faces[0]

                val queryEmbedding = withContext(Dispatchers.Default) {
                    faceProcessor.extractFaceEmbedding(face, bitmap)
                }

                val allFaces = repository.getAllFacesList()

                if (allFaces.isEmpty()) {
                    _uiState.value = RecognitionUiState.NotFound("No hay rostros registrados en la base de datos")
                    return@launch
                }

                val candidates = allFaces.map { faceEntity ->
                    val embedding = ImageUtils.byteArrayToFloatArray(faceEntity.faceEmbedding)
                    Pair(faceEntity.id, embedding)
                }

                val bestMatch = faceProcessor.findBestMatch(
                    queryEmbedding,
                    candidates,
                    threshold = SIMILARITY_THRESHOLD,
                    minSeparationMargin = MIN_SEPARATION_MARGIN
                )

                if (bestMatch != null) {
                    val matchedFace = allFaces.find { it.id == bestMatch.first }
                    if (matchedFace != null) {
                        _uiState.value = RecognitionUiState.Found(
                            face = matchedFace,
                            similarity = bestMatch.second * 100
                        )
                    } else {
                        _uiState.value = RecognitionUiState.NotFound("Rostro no reconocido")
                    }
                } else {
                    val maxScore = candidates.maxOfOrNull {
                        faceProcessor.calculateSimilarity(queryEmbedding, it.second)
                    } ?: 0f
                    _uiState.value = RecognitionUiState.NotFound(
                        "No se encontró una coincidencia (Similitud máxima: ${String.format("%.1f", maxScore * 100)}%)"
                    )
                }

            } catch (e: Exception) {
                _uiState.value = RecognitionUiState.Error("Error: ${e.message}")
            }
        }
    }

    fun resetState() {
        _uiState.value = RecognitionUiState.Initial
        _capturedBitmap.value = null
    }

    override fun onCleared() {
        super.onCleared()
        faceProcessor.release()
    }
}

sealed class RecognitionUiState {
    object Initial : RecognitionUiState()
    object Loading : RecognitionUiState()
    data class Found(val face: FaceEntity, val similarity: Float) : RecognitionUiState()
    data class NotFound(val message: String) : RecognitionUiState()
    data class Error(val message: String) : RecognitionUiState()
}
