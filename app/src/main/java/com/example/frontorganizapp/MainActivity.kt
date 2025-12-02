package com.example.frontorganizapp

// importaciones de chat
import com.aallam.openai.api.chat.ChatMessage
import com.aallam.openai.api.chat.ChatRole
import com.aallam.openai.api.chat.ContentPart
import com.aallam.openai.api.chat.ChatCompletionRequest
import com.aallam.openai.api.chat.TextPart
import com.aallam.openai.api.chat.ImagePart
import com.aallam.openai.api.model.ModelId
import com.aallam.openai.client.OpenAI
import com.aallam.openai.api.http.Timeout
// otras importaciones
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import android.util.Base64
import android.util.Log
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.log

class MainActivity : AppCompatActivity() {

    private lateinit var ivPhoto: ImageView
    private lateinit var btnOpenCamera: Button
    private lateinit var photoUri: Uri
    private lateinit var photoFile: File
    private val CAMERA_PERMISSION_CODE = 100
    private val STORAGE_PERMISSION_CODE = 101
    
    private lateinit var tvRespuesta: TextView
    private lateinit var progressBar: ProgressBar

    // Cliente para la API
    private lateinit var openAI: OpenAI

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)


        // Configuramos el cliente con el token y un timeout larguito por si la imagen pesa
        openAI = OpenAI(
            token = BuildConfig.OPENAI_API_KEY,
            timeout = Timeout(socket = kotlin.time.Duration.parse("60s"))
        )



        ivPhoto = findViewById(R.id.iv_photo)
        btnOpenCamera = findViewById(R.id.btn_open_camera)


        tvRespuesta = findViewById(R.id.tv_respuesta)
        progressBar = findViewById(R.id.progressBar)

        // Botón para arrancar todo el proceso
        btnOpenCamera.setOnClickListener {
            checkCameraPermission()
        }
    }

    // Manejamos el retorno de la cámara
    private val takePictureResult: ActivityResultLauncher<Intent> =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                // Si la foto salió bien, la mostramos y la mandamos a analizar
                ivPhoto.setImageURI(photoUri)
                analizarImagenConChatsito(photoFile)
            } else {
                Toast.makeText(this, "Toma de foto cancelada", Toast.LENGTH_SHORT).show()
            }
        }


    private fun analizarImagenConChatsito(foto: File) {
        // Hacemos esto en background para no congelar la UI
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                // Avisamos al usuario que estamos pensando
                withContext(Dispatchers.Main) {
                    tvRespuesta.text = "Analizando tu espacio con ChatGPT..."
                    progressBar.visibility = View.VISIBLE
                    tvRespuesta.visibility = View.GONE
                }

                // El prompt es clave: le pedimos pasos concretos
                val promptTexto = """
                    Eres un experto en organización de interiores.
                    Analiza esta imagen real y dame 5 pasos accionables
                    para ordenar el espacio, basándote en los objetos que ves.
                """.trimIndent()

                // Convertimos la imagen a Base64 para que la API la entienda
                val imageBytes = foto.readBytes()
                val base64Image = Base64.encodeToString(imageBytes, Base64.NO_WRAP)
                val imageUrl = "data:image/jpeg;base64,$base64Image"

                val contentList = listOf(
                    TextPart(promptTexto),
                    ImagePart(imageUrl)
                )

                // Armamos la petición con el modelo que soporta visión (gpt-4o-mini)
                val request = ChatCompletionRequest(
                    model = ModelId("gpt-4o-mini"),
                    messages = listOf(
                        ChatMessage(
                            role = ChatRole.User,
                            content = contentList
                        )
                    ),
                    maxTokens = 500
                )

                // Llamada a la API (puede tardar)
                val completion = openAI.chatCompletion(request)

                val aiResponse = completion.choices.firstOrNull()?.message?.content
                    ?: "No se recibió una respuesta"

                // Volvemos al hilo principal para pintar la respuesta
                withContext(Dispatchers.Main) {
                    tvRespuesta.text = aiResponse
                    progressBar.visibility = View.GONE
                    tvRespuesta.visibility = View.VISIBLE
                }

            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    tvRespuesta.text = "Error: ${e.message}"
                    Log.e("OpenAI", "Error en la solicitud", e) // Buena práctica loguear el error
                    progressBar.visibility = View.GONE
                    tvRespuesta.visibility = View.VISIBLE
                }
            }
        }
    }

    // Chequeo de permisos encadenado: Cámara -> Almacenamiento -> Abrir cámara
    private fun checkCameraPermission() {
    if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
        != PackageManager.PERMISSION_GRANTED) {
        ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), CAMERA_PERMISSION_CODE)
    } else {
        checkStoragePermission()
    }
    }
    private fun checkStoragePermission() {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), STORAGE_PERMISSION_CODE)
            } else {
                openCamera()
            }
        } else {
            openCamera()
        }
    }

    private fun openCamera() {
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        try {
            // Archivo temporal para guardar la foto full quality
            photoFile = File.createTempFile("photo_", ".jpg", externalCacheDir)
            // FileProvider para compartir el uri con la cámara de forma segura
            photoUri = FileProvider.getUriForFile(
                applicationContext,
                "${applicationContext.packageName}.fileprovider",
                photoFile
            )

            intent.putExtra(MediaStore.EXTRA_OUTPUT, photoUri)
            takePictureResult.launch(intent)

        } catch (e: IOException) {
            e.printStackTrace()
            Toast.makeText(this, "Error al crear el archivo de la foto", Toast.LENGTH_SHORT).show()
        }
    }


    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == CAMERA_PERMISSION_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                checkStoragePermission()
            } else {
                Toast.makeText(this, "Permiso de cámara denegado", Toast.LENGTH_SHORT).show()
            }
        } else if (requestCode == STORAGE_PERMISSION_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                openCamera()
            } else {
                Toast.makeText(this, "Permiso de almacenamiento denegado", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
