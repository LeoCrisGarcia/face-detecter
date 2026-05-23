package com.example.facedetector.ml

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import kotlinx.coroutines.tasks.await
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

class FaceRecognitionProcessor {

    private val options = FaceDetectorOptions.Builder()
        .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
        .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
        .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
        .setMinFaceSize(0.15f)
        .enableTracking()
        .build()

    private val detector = FaceDetection.getClient(options)

    suspend fun detectFaces(bitmap: Bitmap): List<Face> {
        val image = InputImage.fromBitmap(bitmap, 0)
        return try {
            detector.process(image).await()
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun distance(x1: Float, y1: Float, x2: Float, y2: Float): Float {
        return sqrt((x2 - x1).pow(2) + (y2 - y1).pow(2))
    }

    fun extractFaceEmbedding(face: Face, bitmap: Bitmap): FloatArray {
        val features = mutableListOf<Float>()

        val faceWidth = face.boundingBox.width().toFloat()
        val faceHeight = face.boundingBox.height().toFloat()
        val faceSize = sqrt(faceWidth * faceHeight)

        features.add(faceWidth / faceHeight)
        features.add(faceWidth / bitmap.width)
        features.add(faceHeight / bitmap.height)

        val centerX = face.boundingBox.exactCenterX() / bitmap.width
        val centerY = face.boundingBox.exactCenterY() / bitmap.height
        features.add(centerX)
        features.add(centerY)

        val leftEye = face.getLandmark(FaceLandmark.LEFT_EYE)
        val rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE)
        val noseBase = face.getLandmark(FaceLandmark.NOSE_BASE)
        val leftMouth = face.getLandmark(FaceLandmark.MOUTH_LEFT)
        val rightMouth = face.getLandmark(FaceLandmark.MOUTH_RIGHT)
        val bottomMouth = face.getLandmark(FaceLandmark.MOUTH_BOTTOM)
        val leftCheek = face.getLandmark(FaceLandmark.LEFT_CHEEK)
        val rightCheek = face.getLandmark(FaceLandmark.RIGHT_CHEEK)
        val leftEar = face.getLandmark(FaceLandmark.LEFT_EAR)
        val rightEar = face.getLandmark(FaceLandmark.RIGHT_EAR)

        if (leftEye != null && rightEye != null) {
            val eyeDistance = distance(
                leftEye.position.x, leftEye.position.y,
                rightEye.position.x, rightEye.position.y
            ) / faceSize
            features.add(eyeDistance)

            val eyeCenterX = (leftEye.position.x + rightEye.position.x) / 2
            val eyeCenterY = (leftEye.position.y + rightEye.position.y) / 2

            if (noseBase != null) {
                val eyeToNose = distance(
                    eyeCenterX, eyeCenterY,
                    noseBase.position.x, noseBase.position.y
                ) / faceSize
                features.add(eyeToNose)

                if (leftMouth != null && rightMouth != null) {
                    val mouthWidth = distance(
                        leftMouth.position.x, leftMouth.position.y,
                        rightMouth.position.x, rightMouth.position.y
                    ) / faceSize
                    features.add(mouthWidth)

                    val noseToMouthCenter = distance(
                        noseBase.position.x, noseBase.position.y,
                        (leftMouth.position.x + rightMouth.position.x) / 2,
                        (leftMouth.position.y + rightMouth.position.y) / 2
                    ) / faceSize
                    features.add(noseToMouthCenter)

                    features.add(mouthWidth / eyeDistance)
                }
            }
        }

        if (leftCheek != null && rightCheek != null) {
            val cheekDistance = distance(
                leftCheek.position.x, leftCheek.position.y,
                rightCheek.position.x, rightCheek.position.y
            ) / faceSize
            features.add(cheekDistance)
        }

        if (leftEar != null && leftEye != null) {
            val leftEarToEye = distance(
                leftEar.position.x, leftEar.position.y,
                leftEye.position.x, leftEye.position.y
            ) / faceSize
            features.add(leftEarToEye)
        } else {
            features.add(0f)
        }

        if (rightEar != null && rightEye != null) {
            val rightEarToEye = distance(
                rightEar.position.x, rightEar.position.y,
                rightEye.position.x, rightEye.position.y
            ) / faceSize
            features.add(rightEarToEye)
        } else {
            features.add(0f)
        }

        face.allLandmarks.forEach { landmark ->
            val relX = (landmark.position.x - face.boundingBox.exactCenterX()) / faceWidth
            val relY = (landmark.position.y - face.boundingBox.exactCenterY()) / faceHeight
            features.add(relX)
            features.add(relY)
        }

        face.headEulerAngleX?.let { features.add(it / 90f) } ?: features.add(0f)
        face.headEulerAngleY?.let { features.add(it / 90f) } ?: features.add(0f)
        face.headEulerAngleZ?.let { features.add(it / 90f) } ?: features.add(0f)

        face.smilingProbability?.let { features.add(it) } ?: features.add(0f)
        face.leftEyeOpenProbability?.let { features.add(it) } ?: features.add(0f)
        face.rightEyeOpenProbability?.let { features.add(it) } ?: features.add(0f)

        if (leftEye != null && rightEye != null && noseBase != null) {
            val leftSide = distance(
                leftEye.position.x, leftEye.position.y,
                noseBase.position.x, noseBase.position.y
            )
            val rightSide = distance(
                rightEye.position.x, rightEye.position.y,
                noseBase.position.x, noseBase.position.y
            )
            val asymmetry = abs(leftSide - rightSide) / faceSize
            features.add(asymmetry)
        } else {
            features.add(0f)
        }

        return normalizeEmbedding(features.toFloatArray())
    }

    private fun normalizeEmbedding(embedding: FloatArray): FloatArray {
        val magnitude = sqrt(embedding.map { it * it }.sum())
        return if (magnitude > 0) {
            embedding.map { it / magnitude }.toFloatArray()
        } else {
            embedding
        }
    }

    fun calculateSimilarity(embedding1: FloatArray, embedding2: FloatArray): Float {
        if (embedding1.size != embedding2.size) return 0f

        var dotProduct = 0f
        var magnitude1 = 0f
        var magnitude2 = 0f

        for (i in embedding1.indices) {
            dotProduct += embedding1[i] * embedding2[i]
            magnitude1 += embedding1[i] * embedding1[i]
            magnitude2 += embedding2[i] * embedding2[i]
        }

        magnitude1 = sqrt(magnitude1)
        magnitude2 = sqrt(magnitude2)

        if (magnitude1 == 0f || magnitude2 == 0f) return 0f

        val cosineSimilarity = dotProduct / (magnitude1 * magnitude2)
        return (cosineSimilarity + 1) / 2
    }

    fun findBestMatch(
        queryEmbedding: FloatArray,
        candidates: List<Pair<Long, FloatArray>>,
        threshold: Float = 0.65f,
        minSeparationMargin: Float = 0.05f
    ): Pair<Long, Float>? {
        if (candidates.isEmpty()) return null

        val similarities = candidates.map { (id, candidateEmbedding) ->
            val similarity = calculateSimilarity(queryEmbedding, candidateEmbedding)
            Triple(id, similarity, candidateEmbedding)
        }.sortedByDescending { it.second }

        similarities.forEachIndexed { index, (id, similarity, _) ->
            android.util.Log.d("FaceRecognition", "#${index + 1} - ID: $id -> ${(similarity * 100).toInt()}%")
        }

        val bestMatch = similarities.firstOrNull()
        val secondBest = similarities.getOrNull(1)

        if (bestMatch == null) return null

        val (bestId, bestSimilarity, _) = bestMatch

        if (bestSimilarity <= threshold) return null

        if (secondBest != null) {
            val (_, secondSimilarity, _) = secondBest
            val separation = bestSimilarity - secondSimilarity
            if (separation < minSeparationMargin) return null
        }

        return Pair(bestId, bestSimilarity)
    }

    fun validateFaceQuality(face: Face, bitmap: Bitmap): Pair<Boolean, String> {
        val faceWidth = face.boundingBox.width()
        val faceHeight = face.boundingBox.height()
        val imageWidth = bitmap.width
        val imageHeight = bitmap.height

        val faceArea = faceWidth * faceHeight
        val imageArea = imageWidth * imageHeight
        val faceRatio = faceArea.toFloat() / imageArea.toFloat()

        if (faceRatio < 0.05f) {
            return Pair(false, "Rostro demasiado pequeño. Acércate más a la cámara.")
        }

        if (faceWidth < 80 || faceHeight < 80) {
            return Pair(false, "Resolución insuficiente. Mejora la calidad de la imagen.")
        }

        val angleY = face.headEulerAngleY ?: 0f
        val angleX = face.headEulerAngleX ?: 0f
        val angleZ = face.headEulerAngleZ ?: 0f

        if (abs(angleY) > 25f) {
            return Pair(false, "Gira el rostro hacia el frente. Ángulo lateral muy pronunciado.")
        }

        if (abs(angleX) > 20f) {
            return Pair(false, "Manten la cabeza recta. Ángulo vertical muy pronunciado.")
        }

        if (abs(angleZ) > 15f) {
            return Pair(false, "Inclina menos la cabeza. Ángulo de rotación muy pronunciado.")
        }

        val requiredLandmarks = listOf(
            FaceLandmark.LEFT_EYE,
            FaceLandmark.RIGHT_EYE,
            FaceLandmark.NOSE_BASE,
            FaceLandmark.MOUTH_LEFT,
            FaceLandmark.MOUTH_RIGHT
        )

        val missingLandmarks = requiredLandmarks.count { landmarkType ->
            face.getLandmark(landmarkType) == null
        }

        if (missingLandmarks > 0) {
            return Pair(false, "No se detectaron todos los puntos faciales. Mejora la iluminación.")
        }

        val leftEyeOpen = face.leftEyeOpenProbability ?: 1f
        val rightEyeOpen = face.rightEyeOpenProbability ?: 1f

        if (leftEyeOpen < 0.3f || rightEyeOpen < 0.3f) {
            return Pair(false, "Abre bien los ojos para el reconocimiento.")
        }

        return Pair(true, "Calidad del rostro aceptable")
    }

    fun release() {
        detector.close()
    }
}
