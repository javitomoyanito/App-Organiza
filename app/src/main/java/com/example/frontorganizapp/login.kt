package com.example.frontorganizapp

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.material.button.MaterialButton

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

class Login : AppCompatActivity() {

    private lateinit var mGoogleSingInClient: GoogleSignInClient
    private val singInLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
            try {
                val account = task.getResult(ApiException::class.java)!!
                guardarUsuarioEnFirestore(account)
            } catch (e: ApiException) {
                Log.w("GoogleSignIn", "Falló el inicio de sesión: code=" + e.statusCode)
                Toast.makeText(this, "Error al iniciar sesión", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.loginfront)


        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken("27427988713-cmevol0g9fe2tdcidi2cc85alis2da5p.apps.googleusercontent.com")
            .requestEmail()
            .build()
        mGoogleSingInClient = GoogleSignIn.getClient(this, gso)

        val account = GoogleSignIn.getLastSignedInAccount(this)
        if (account != null) {
            irAMainActivity()
        }

        val btnGoogleLogin: MaterialButton = findViewById(R.id.btn_google_login)
        btnGoogleLogin.setOnClickListener {
            iniciarGoogleSignIn()
        }

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
    }

    private fun iniciarGoogleSignIn() {
        mGoogleSingInClient.signOut().addOnCompleteListener {
            val signInIntent = mGoogleSingInClient.signInIntent
            singInLauncher.launch(signInIntent)
        }
    }


    private fun guardarUsuarioEnFirestore(account: GoogleSignInAccount) {
        val db = FirebaseFirestore.getInstance()
        val usuario = hashMapOf(
            "uid" to account.id,
            "nombre" to account.displayName,
            "email" to account.email,
            "fotoUrl" to account.photoUrl.toString(),
            "ultimoLogin" to System.currentTimeMillis()
        )

        account.id?.let { uid ->
            db.collection("usuarios").document(uid)
                .set(usuario, SetOptions.merge())
                .addOnSuccessListener {
                    Toast.makeText(this, "¡Bienvenido ${account.displayName}!", Toast.LENGTH_SHORT).show()
                    irAMainActivity()
                }
                .addOnFailureListener { e ->
                    Toast.makeText(this, "Error guardando datos: ${e.message}", Toast.LENGTH_SHORT).show()
                    Log.e("Firestore", "Error al guardar usuario", e)
                    irAMainActivity()
                }
        }
    }

    private fun irAMainActivity() {
        val intent = Intent(this, MainActivity::class.java)
        startActivity(intent)
        finish()
    }
}