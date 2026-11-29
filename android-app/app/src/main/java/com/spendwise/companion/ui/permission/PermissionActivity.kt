package com.spendwise.companion.ui.permission

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.spendwise.companion.SpendWiseApp
import com.spendwise.companion.data.api.ApiClient
import com.spendwise.companion.data.model.UpdateSettingsRequest
import com.spendwise.companion.databinding.ActivityPermissionBinding
import com.spendwise.companion.ui.status.MainActivity
import kotlinx.coroutines.launch

class PermissionActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPermissionBinding
    private val prefs by lazy { SpendWiseApp.instance.preferencesManager }

    private val requestSmsPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            // Permission granted by explicit user action
            prefs.isSmsTrackingEnabled = true
            syncTrackingStatusWithBackend(true)
        } else {
            // Permission declined - never nag or restrict
            prefs.isSmsTrackingEnabled = false
            syncTrackingStatusWithBackend(false)
        }
        navigateToMain()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPermissionBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Option 1: Explicit Opt-In
        binding.btnEnableTracking.setOnClickListener {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECEIVE_SMS
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                prefs.isSmsTrackingEnabled = true
                syncTrackingStatusWithBackend(true)
                navigateToMain()
            } else {
                requestSmsPermissionLauncher.launch(Manifest.permission.RECEIVE_SMS)
            }
        }

        // Option 2: Maybe Later
        binding.btnMaybeLater.setOnClickListener {
            prefs.isSmsTrackingEnabled = false
            syncTrackingStatusWithBackend(false)
            navigateToMain()
        }
    }

    private fun syncTrackingStatusWithBackend(enabled: Boolean) {
        val token = prefs.authToken ?: return
        lifecycleScope.launch {
            try {
                val api = ApiClient.getApi(prefs.backendUrl)
                api.updateSettings("Bearer $token", UpdateSettingsRequest(smsTrackingEnabled = enabled))
            } catch (_: Exception) {
                // Best-effort update; local preference takes precedence
            }
        }
    }

    private fun navigateToMain() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        finish()
    }
}
