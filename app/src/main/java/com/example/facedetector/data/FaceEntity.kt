package com.example.facedetector.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Index

@Entity(
    tableName = "faces",
    indices = [Index(value = ["dni"], unique = true)]
)
data class FaceEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val dni: String,

    val nombre: String,

    val imagenBytes: ByteArray,

    val faceEmbedding: ByteArray,

    val timestamp: Long = System.currentTimeMillis()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as FaceEntity

        if (id != other.id) return false
        if (dni != other.dni) return false
        if (nombre != other.nombre) return false
        if (!imagenBytes.contentEquals(other.imagenBytes)) return false
        if (!faceEmbedding.contentEquals(other.faceEmbedding)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + dni.hashCode()
        result = 31 * result + nombre.hashCode()
        result = 31 * result + imagenBytes.contentHashCode()
        result = 31 * result + faceEmbedding.contentHashCode()
        return result
    }
}
