
package com.example.dietpalmichele.schermate

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.dietpalmichele.R
import com.example.dietpalmichele.ui.theme.IndacoChiaro
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException

// La schermata per entrare o registrarsi
@Composable
fun AccessoScreen(
    onAccessoRiuscito: () -> Unit,
    modifier: Modifier = Modifier
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var inRegistrazione by remember { mutableStateOf(false) }
    var inCaricamento by remember { mutableStateOf(false) }
    var errore by remember { mutableStateOf<String?>(null) }

    val auth = remember { FirebaseAuth.getInstance() }

    // Controlla i campi, poi entra o crea l'account
    fun invia() {
        val emailPulita = email.trim()
        if (emailPulita.isEmpty() || password.isEmpty()) {
            errore = "Inserisci email e password."
            return
        }
        if (inRegistrazione && password.length < 6) {
            errore = "La password deve avere almeno 6 caratteri."
            return
        }
        inCaricamento = true
        errore = null
        val operazione = if (inRegistrazione) {
            auth.createUserWithEmailAndPassword(emailPulita, password)
        } else {
            auth.signInWithEmailAndPassword(emailPulita, password)
        }
        operazione.addOnCompleteListener { esito ->
            inCaricamento = false
            if (esito.isSuccessful) {
                onAccessoRiuscito()
            } else {
                errore = messaggioErrore(esito.exception)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // l'icona dell'app
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(IndacoChiaro),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.requiredSize(144.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        Text("DietPal", style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(4.dp))
        Text(
            if (inRegistrazione) "Crea il tuo account" else "Accedi al tuo account",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(32.dp))

        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email") },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password") },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth()
        )

        errore?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = MaterialTheme.colorScheme.error)
        }

        Spacer(Modifier.height(24.dp))
        if (inCaricamento) {
            CircularProgressIndicator()
        } else {
            PulsantePrincipale(
                if (inRegistrazione) "Registrati" else "Accedi",
                onClick = { invia() }
            )
        }
        Spacer(Modifier.height(8.dp))

        TextButton(
            onClick = {
                inRegistrazione = !inRegistrazione
                errore = null
            },
            enabled = !inCaricamento
        ) {
            Text(
                if (inRegistrazione) "Hai già un account? Accedi"
                else "Non hai un account? Registrati"
            )
        }
    }
}

// Trasforma l'errore di Firebase in una frase semplice
private fun messaggioErrore(e: Exception?): String = when (e) {
    is FirebaseAuthWeakPasswordException -> "La password è troppo debole."
    is FirebaseAuthUserCollisionException -> "Esiste già un account con questa email."
    is FirebaseAuthInvalidUserException -> "Account non trovato."
    is FirebaseAuthInvalidCredentialsException -> "Email o password non corretta."
    is FirebaseNetworkException -> "Connessione assente: controlla internet."
    else -> "Errore: ${e?.localizedMessage ?: "riprova"}"
}
