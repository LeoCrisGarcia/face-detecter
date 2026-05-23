# 📱 Arquitectura de la Aplicación Face Detector

## 🎯 Descripción General

Esta es una aplicación de **reconocimiento facial** que permite:
- ✅ Registrar personas con su foto, DNI (8 dígitos) y nombre
- 🔍 Reconocer personas a partir de una foto
- 📋 Ver lista de todas las personas registradas
- ✏️ Actualizar fotos (con validación de similitud)
- 🗑️ Eliminar registros

## 🏗️ Arquitectura

La aplicación sigue el patrón **MVVM (Model-View-ViewModel)** con **Clean Architecture**:

```
┌─────────────────────────────────────────────────────────┐
│                      UI (Compose)                       │
│  HomeScreen, RegisterScreen, RecognitionScreen, etc.    │
└─────────────────┬───────────────────────────────────────┘
                  │ observa StateFlow
┌─────────────────▼───────────────────────────────────────┐
│                    ViewModels                           │
│  RegisterVM, RecognitionVM, ListVM, DetailVM            │
└─────────────────┬───────────────────────────────────────┘
                  │ usa
┌─────────────────▼───────────────────────────────────────┐
│              Repository (FaceRepository)                │
│         Lógica de negocio y validaciones                │
└─────────────────┬───────────────────────────────────────┘
                  │ accede
┌─────────────────▼───────────────────────────────────────┐
│        Database (Room SQLite) + ML Kit + Utils          │
│  FaceDao, FaceEntity, FaceRecognitionProcessor          │
│  ImageUtils (conversión embedding/bytes)                │
└─────────────────────────────────────────────────────────┘
```

## 📂 Estructura de Carpetas

```
app/src/main/java/com/example/facedetector/
├── 📁 data/                    # Capa de Datos
│   ├── FaceEntity.kt          # Entidad de tabla (persona registrada)
│   ├── FaceDao.kt             # Operaciones de BD (CRUD)
│   ├── FaceDatabase.kt        # Configuración de Room
│   └── FaceRepository.kt      # Intermediario con lógica de negocio
│
├── 📁 ml/                      # Machine Learning
│   └── FaceRecognitionProcessor.kt # Detección y comparación facial (ML Kit)
│
├── 📁 utils/                   # Utilidades
│   └── ImageUtils.kt          # Conversión Bitmap/ByteArray/FloatArray, scaling
│
├── 📁 viewmodel/               # Capa de Lógica de Negocio
│   ├── RegisterViewModel.kt   # Lógica de registro
│   ├── RecognitionViewModel.kt # Lógica de reconocimiento
│   ├── ListViewModel.kt       # Lógica de lista
│   └── DetailViewModel.kt     # Lógica de detalle/edición
│
├── 📁 ui/                      # Capa de Presentación
│   ├── screens/               # Pantallas de la app
│   │   ├── HomeScreen.kt      # Menú principal
│   │   ├── RegisterScreen.kt  # Registrar persona
│   │   ├── RecognitionScreen.kt # Reconocer persona
│   │   ├── ListScreen.kt      # Lista de registrados
│   │   └── DetailScreen.kt    # Detalle y edición
│   └── theme/                 # Tema de la app
│
├── 📁 navigation/              # Navegación
│   ├── Screen.kt              # Definición de rutas
│   └── NavigationGraph.kt     # Grafo de navegación
│
└── MainActivity.kt             # Punto de entrada de la app
```

## 🔄 Flujo de Datos

### 1️⃣ Registro de Persona
```
Usuario captura foto → RegisterScreen → RegisterViewModel
                                           ↓
                                 Valida DNI (8 dígitos)
                                 Valida nombre (no vacío)
                                 Verifica DNI no duplicado
                                           ↓
                         FaceRecognitionProcessor.detectFaces()
                                (Detecta rostro con ML Kit)
                                           ↓
                              Verifica que hay 1 solo rostro
                                           ↓
                         FaceRecognitionProcessor.validateFaceQuality()
                         (Valida ángulos, tamaño, ojos abiertos, iluminación)
                                           ↓
                      FaceRecognitionProcessor.extractFaceEmbedding()
                     (Extrae embedding geométrico normalizado ~40 dims)
                                           ↓
                              ImageUtils.scaleBitmap() (800px max)
                              ImageUtils.floatArrayToByteArray()
                                           ↓
                              Repository.insertFace()
                                           ↓
                                   Room SQLite
                                 (Guarda en BD)
```

### 2️⃣ Reconocimiento de Persona
```
Usuario captura foto → RecognitionScreen → RecognitionViewModel
                                              ↓
                        FaceRecognitionProcessor.detectFaces()
                                              ↓
                   FaceRecognitionProcessor.extractFaceEmbedding()
                   (Extrae embedding del rostro capturado)
                                              ↓
                          Repository.getAllFacesList()
                          (Obtiene todos los registrados)
                                              ↓
                 Para cada persona en BD:
                 ImageUtils.byteArrayToFloatArray()
                 (Convierte embedding almacenado a FloatArray)
                                              ↓
                 FaceRecognitionProcessor.calculateSimilarity()
                 (Similitud coseno entre embeddings)
                                              ↓
               FaceRecognitionProcessor.findBestMatch()
               (Mejor score + margen de separación ≥ 5%)
                                              ↓
                    ¿Similitud >= 65%?
                    ├─ SÍ → Persona reconocida ✅
                    └─ NO → No encontrado ❌
```

### 3️⃣ Actualización de Foto
```
Usuario captura nueva foto → DetailScreen → DetailViewModel
                                               ↓
                           Detecta rostro en nueva foto
                                               ↓
                           Extrae embedding del nuevo rostro
                                               ↓
               Convierte embedding actual desde byte[]
                   ImageUtils.byteArrayToFloatArray()
                                               ↓
               FaceRecognitionProcessor.calculateSimilarity()
               (Similitud coseno entre embeddings)
                                               ↓
                       ¿Similitud >= 70%?
                       ├─ SÍ → Actualiza foto + embedding ✅
                       └─ NO → Rechaza (no es la misma persona) ❌
```

## 🗄️ Base de Datos (Room SQLite)

### Tabla: `faces`
| Campo          | Tipo       | Descripción                              |
|----------------|------------|------------------------------------------|
| id             | Long (PK)  | ID autogenerado                          |
| dni            | String     | DNI de 8 dígitos (índice único)          |
| nombre         | String     | Nombre de la persona                     |
| imagenBytes    | ByteArray  | Foto comprimida en JPEG (80% calidad, 800px max) |
| faceEmbedding  | ByteArray  | Embedding geométrico ~160 bytes (FloatArray serializado) |
| timestamp      | Long       | Fecha/hora de creación                   |

**Índice único en DNI:** Previene registros duplicados del mismo DNI.

## 🤖 Machine Learning (ML Kit)

### Configuración del Detector
```kotlin
PERFORMANCE_MODE_ACCURATE  // Precisión > velocidad
LANDMARK_MODE_ALL          // Detecta todos los puntos clave
CLASSIFICATION_MODE_ALL    // Clasifica sonrisa y ojos
MinFaceSize = 15%          // Tamaño mínimo del rostro
```

### Características Extraídas (Embedding ~40 dimensiones)
1. **Proporciones faciales**: ancho/alto, centro relativo
2. **Distancias relativas**: entre-ojos, ojo-nariz, ancho boca, nariz-boca (normalizadas)
3. **Landmarks** (10 puntos): posición relativa al centro del bounding box
4. **Ángulos de Euler**: Rotación de cabeza (X, Y, Z) normalizados
5. **Probabilidades**: sonrisa, ojos abiertos
6. **Asimetría facial**: diferencia lado izquierdo/derecho

### Validación de Calidad de Rostro
Antes de registrar, se valida:
- Tamaño mínimo del rostro (≥ 5% del área de la imagen)
- Resolución mínima (≥ 80px por lado)
- Ángulo lateral ≤ 25° (yaw)
- Ángulo vertical ≤ 20° (pitch)
- Rotación ≤ 15° (roll)
- Todos los landmarks clave presentes (ojos, nariz, boca)
- Ojos abiertos (probabilidad ≥ 0.3)

### Algoritmo de Comparación (Embeddings + Coseno)
```
1. Extraer embedding geométrico (~40 dimensiones) de cada rostro
   - Ratios faciales (ancho/alto, proporciones)
   - Distancias relativas entre landmarks normalizadas por tamaño facial
   - Ángulos de Euler normalizados
   - Probabilidades de clasificación
   - Asimetría facial
2. Normalizar cada embedding a vector unitario (magnitud = 1)
3. Calcular similitud coseno: cosine = dotProduct(v1, v2) / (|v1| * |v2|)
   - Rango original: [-1, 1]
   - Normalizado a [0, 1]: similarity = (cosine + 1) / 2
4. Encontrar mejor candidato con findBestMatch():
   - Ordena candidatos por similitud descendente
   - Verifica umbral mínimo (65% reconocimiento, 70% actualización)
   - Verifica margen de separación ≥ 5% vs segundo mejor candidato
   - Rechaza si hay ambigüedad (dos candidatos muy cercanos)
```

**Umbrales de Similitud:**
- Reconocimiento: **65%** (más permisivo)
- Actualización de foto: **70%** (más estricto)

## 🎨 UI (Jetpack Compose)

Toda la interfaz está construida con **Jetpack Compose** (UI declarativa).

### Pantallas
1. **HomeScreen**: Menú con 3 opciones (Registrar, Reconocer, Lista)
2. **RegisterScreen**: Cámara + campos DNI y nombre
3. **RecognitionScreen**: Cámara + resultado de reconocimiento
4. **ListScreen**: Lista reactiva de personas (LazyColumn)
5. **DetailScreen**: Detalle + actualizar foto + eliminar

### Estados de UI (Sealed Classes)
```kotlin
sealed class RegisterUiState {
    object Initial      // Estado inicial
    object Loading      // Procesando
    data class Success  // Éxito con mensaje
    data class Error    // Error con mensaje
}
```

Cada ViewModel tiene su propio UiState que la pantalla observa para reaccionar.

## 🔐 Validaciones Implementadas

✅ **DNI**:
- Exactamente 8 dígitos numéricos
- No puede repetirse (índice único en BD)

✅ **Nombre**:
- No puede estar vacío

✅ **Rostro**:
- Debe detectarse exactamente 1 rostro
- Validación de calidad: tamaño, ángulos, iluminación, ojos abiertos
- No se permiten múltiples rostros

✅ **Reconocimiento**:
- Similitud coseno entre embeddings normalizados
- Umbral mínimo: 65%
- Margen de separación ≥ 5% vs segundo mejor candidato (evita ambigüedad)

✅ **Actualización de Foto**:
- Nueva foto debe ser >= 70% similar a la actual
- Previene cambiar foto por otra persona

## 📊 Tecnologías Utilizadas

| Tecnología           | Propósito                          |
|----------------------|------------------------------------|
| Kotlin               | Lenguaje de programación           |
| Jetpack Compose      | UI declarativa                     |
| Room                 | Base de datos SQLite               |
| ML Kit Face Detection| Detección facial                   |
| Coroutines + Flow    | Programación asíncrona             |
| Navigation Compose   | Navegación entre pantallas         |
| CameraX              | Acceso a cámara                    |
| ViewModel            | Gestión de estado                  |

## 🔄 Flujo de Estados (StateFlow)

```kotlin
ViewModel mantiene:
private val _state = MutableStateFlow(InitialState)
val state: StateFlow = _state.asStateFlow()

UI observa:
val state by viewModel.state.collectAsState()

Cuando state cambia → UI se recompone automáticamente
```

## 🎯 Características Especiales

### 1. Lista Reactiva
La lista de personas se actualiza automáticamente cuando se agrega/elimina alguien gracias a `Flow<List<FaceEntity>>`.

### 2. Actualización Segura de Foto
Al actualizar una foto, el sistema verifica que la nueva foto sea similar (70%) a la actual, evitando suplantaciones.

### 3. Factory Pattern para DetailViewModel
Como DetailViewModel necesita recibir el DNI como parámetro, usa un Factory personalizado:
```kotlin
val viewModel: DetailViewModel = viewModel(
    factory = DetailViewModel.Factory(dni)
)
```

### 4. Limpieza de Recursos
Todos los ViewModels liberan el `FaceRecognitionProcessor` en `onCleared()` para evitar memory leaks.

## 📝 Resumen de Responsabilidades

| Capa          | Responsabilidad                                    |
|---------------|-----------------------------------------------------|
| **UI**        | Mostrar datos, capturar entrada del usuario        |
| **ViewModel** | Lógica de negocio, validaciones, gestión de estado |
| **Repository**| Abstracción de fuente de datos, validaciones de BD |
| **DAO**       | Operaciones CRUD en SQLite                          |
| **ML Service**| Detección, embeddings y comparación facial (ML Kit)  |
| **Utils**     | Conversión de tipos (Bitmap, ByteArray, FloatArray) |

## 🚀 Puntos de Mejora Futuros

1. ✨ Implementar migraciones de BD (en vez de destructive)
2. 🔒 Agregar encriptación de imágenes
3. 📊 Reemplazar embeddings geométricos por TensorFlow Lite (modelo FaceNet)
4. 🎨 Agregar animaciones en transiciones
5. 🧪 Agregar tests unitarios e instrumentados
6. 🌐 Sincronización con servidor remoto

---

**¡La aplicación está completamente documentada! 🎉**

Todos los archivos tienen comentarios detallados explicando cada concepto.

