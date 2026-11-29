package com.spendwise.companion.ui.auth

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.spendwise.companion.SpendWiseApp
import com.spendwise.companion.data.api.ApiClient
import com.spendwise.companion.data.model.LoginRequest
import com.spendwise.companion.databinding.ActivityLoginBinding
import com.spendwise.companion.ui.intro.IntroActivity
import com.spendwise.companion.ui.status.MainActivity
import kotlinx.coroutines.launch

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private val prefs by lazy { SpendWiseApp.instance.preferencesManager }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // If already logged in, navigate directly to Main Hub
        if (prefs.isLoggedIn()) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }

        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.etServerUrl.setText(prefs.backendUrl)

        binding.btnConnect.setOnClickListener {
            attemptLogin()
        }
    }

    private fun attemptLogin() {
        val email = binding.etEmail.text?.toString()?.trim().orEmpty()
        val password = binding.etPassword.text?.toString().orEmpty()
        val serverUrl = binding.etServerUrl.text?.toString()?.trim().orEmpty()

        if (email.isBlank()) {
            showError("Please enter your email address.")
            return
        }
        if (password.isBlank()) {
            showError("Please enter your password.")
            return
        }
        if (serverUrl.isBlank()) {
            showError("Please specify your SpendWise backend server URL.")
            return
        }

        setLoading(true)
        hideError()

        lifecycleScope.launch {
            try {
                prefs.backendUrl = serverUrl
                val api = ApiClient.getApi(serverUrl)
                val response = api.login(LoginRequest(email, password))

                if (response.isSuccessful && response.body() != null) {
                    val body = response.body()!!
                    prefs.authToken = body.token
                    prefs.userEmail = body.user.email
                    prefs.userName = body.user.name

                    // Proceed to SMS tracking onboarding
                    startActivity(Intent(this@LoginActivity, IntroActivity::class.java))
                    finish()
                } else {
                    val errorMsg = response.errorBody()?.string()
                    showError(
                        if (!errorMsg.isNullOrBlank() && errorMsg.contains("message")) {
                            "Invalid credentials or connection rejected."
                        } else {
                            "Login failed (HTTP ${response.code()}). Please verify credentials."
                        }
                    )
                }
            } catch (e: Exception) {
                showError("Unable to reach SpendWise server at $serverUrl: ${e.localizedMessage ?: "Connection error"}")
            } finally {
                setLoading(false)
            }
        }
    }

    private fun setLoading(loading: Boolean) {
        binding.progressBar.visibility = if (loading) View.VISIBLE else View.GONE
        binding.btnConnect.isEnabled = !loading
    }

    private fun showError(msg: String) {
        binding.tvErrorBanner.text = msg
        binding.tvErrorBanner.visibility = View.VISIBLE
    }

    private fun hideError() {
        binding.tvErrorBanner.visibility = View.GONE
    }
}
