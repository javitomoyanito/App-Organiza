package com.example.frontorganizapp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.bumptech.glide.request.RequestOptions
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.example.frontorganizapp.databinding.ActivityMainBinding


// --- IMPORTACIONES DE GEMINI ---
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import android.app.Activity
class MainActivity : AppCompatActivity() {

    private lateinit var ivPhoto: ImageView
    private lateinit var btnOpenCamera: Button
    private lateinit var photoUri: Uri
    private lateinit var photoFile: File
    private val CAMERA_PERMISSION_CODE = 100
    private val STORAGE_PERMISSION_CODE = 101

    private lateinit var tvRespuesta: TextView
    private lateinit var progressBar: ProgressBar

    private lateinit var generativeModel: GenerativeModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        generativeModel = GenerativeModel(
            modelName = "gemini-2.5-flash",
            apiKey = BuildConfig.GEMINI_API_KEY
        )

        ivPhoto = findViewById(R.id.iv_photo)
        btnOpenCamera = findViewById(R.id.btn_open_camera)
        tvRespuesta = findViewById(R.id.tv_respuesta)
        progressBar = findViewById(R.id.progressBar)

        val ivProfilePic: ImageView = findViewById(R.id.iv_profile_pic)
        val tvUserName: TextView = findViewById(R.id.tv_user_name)
        val account = GoogleSignIn.getLastSignedInAccount(this)
        if (account != null) {
            tvUserName.text = account.displayName ?: "Usuario"
            val photoUrl = account.photoUrl
            if (photoUrl != null) {
                Glide.with(this)
                    .load(photoUrl)
                    .apply(RequestOptions.circleCropTransform())
                    .into(ivProfilePic)
            }
        }

        btnOpenCamera.setOnClickListener {
            checkCameraPermission()
        }

        val btnLogout: Button = findViewById(R.id.btn_logout)
        btnLogout.setOnClickListener {
            val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN).build()
            val googleSignInClient = GoogleSignIn.getClient(this, gso)
            googleSignInClient.signOut().addOnCompleteListener {
                val intent = Intent(this, Login::class.java)
                startActivity(intent)
                finish()
                Toast.makeText(this, "Sesión cerrada", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val takePictureResult: ActivityResultLauncher<Intent> =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                ivPhoto.scaleType = ImageView.ScaleType.CENTER_CROP
                ivPhoto.setImageURI(photoUri)
                analizarImagenConGemini(photoFile)
            } else {
                Toast.makeText(this, "Toma de foto cancelada", Toast.LENGTH_SHORT).show()
            }
        }

    private fun analizarImagenConGemini(foto: File) {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                withContext(Dispatchers.Main) {
                    tvRespuesta.text = "Analizando tu espacio con Gemini..."
                    progressBar.visibility = View.VISIBLE
                    tvRespuesta.visibility = View.GONE
                }
                val bitmap = BitmapFactory.decodeFile(foto.absolutePath)
                val promptTexto = """
                        Eres un experto en organización de interiores.
                        
                        Analiza esta imagen real y dame 5 pasos accionables en caso de ser muchas cosas,
                        
                        si en la imagen son pocas cosas o sencillas solo dame de 2 a 3 pasos,
                        
                        cortos, sencillos pero que te ayuden
                        
                        para ordenar el espacio, basándote en los objetos que ves, que sean mensajes claros, organico, evita los asteriscos
                        
                        a la hora de explicar y separa los pasos con saltos de línea.
                """.trimIndent()

                val inputContent = content {
                    image(bitmap)
                    text(promptTexto)
                }
                val response = generativeModel.generateContent(inputContent)
                withContext(Dispatchers.Main) {
                    tvRespuesta.text = response.text ?: "No se recibió respuesta."
                    progressBar.visibility = View.GONE
                    tvRespuesta.visibility = View.VISIBLE
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    tvRespuesta.text = "Error: ${e.localizedMessage}"
                    Log.e("Gemini", "Error en la solicitud", e)
                    progressBar.visibility = View.GONE
                    tvRespuesta.visibility = View.VISIBLE
                }
            }
        }
    }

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
            photoFile = File.createTempFile("photo_", ".jpg", externalCacheDir)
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