package com.spendwise.companion.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.work.WorkManager
import com.spendwise.companion.SpendWiseApp
import com.spendwise.companion.data.api.ApiClient
import com.spendwise.companion.data.model.UpdateSettingsRequest
import com.spendwise.companion.databinding.ActivitySettingsBinding
import com.spendwise.companion.ui.auth.LoginActivity
import com.spendwise.companion.ui.permission.PermissionActivity
import kotlinx.coroutines.launch

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private val prefs by lazy { SpendWiseApp.instance.preferencesManager }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupViews()
    }

    private var isUpdatingSwitch = false

    private fun setupViews() {
        binding.tvConfiguredServerUrl.text = prefs.backendUrl
        val hasSmsPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECEIVE_SMS
        ) == PackageManager.PERMISSION_GRANTED

        isUpdatingSwitch = true
        binding.switchTracking.isChecked = hasSmsPermission && prefs.isSmsTrackingEnabled
        isUpdatingSwitch = false

        binding.switchTracking.setOnCheckedChangeListener { _, isChecked ->
            if (isUpdatingSwitch) return@setOnCheckedChangeListener
            val currentlyGranted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECEIVE_SMS
            ) == PackageManager.PERMISSION_GRANTED

            if (isChecked && !currentlyGranted) {
                isUpdatingSwitch = true
                binding.switchTracking.isChecked = false
                isUpdatingSwitch = false
                startActivity(Intent(this, PermissionActivity::class.java))
                return@setOnCheckedChangeListener
            }

            prefs.isSmsTrackingEnabled = isChecked
            syncTrackingStateWithBackend(isChecked)
        }

        binding.btnDisconnect.setOnClickListener {
            showDisconnectConfirmation()
        }
    }

    private fun showDisconnectConfirmation() {
        AlertDialog.Builder(this)
            .setTitle(com.spendwise.companion.R.string.disconnect_confirm_title)
            .setMessage(com.spendwise.companion.R.string.disconnect_confirm_message)
            .setPositiveButton("Disconnect") { _, _ ->
                disconnectDevice()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun disconnectDevice() {
        val token = prefs.authToken
        lifecycleScope.launch {
            if (!token.isNullOrBlank()) {
                try {
                    val api = ApiClient.getApi(prefs.backendUrl)
                    api.disconnectDevice("Bearer $token")
                } catch (_: Exception) {
                    // Best-effort remote unlink; local wipe is mandatory
                }
            }

            WorkManager.getInstance(applicationContext).cancelAllWork()
            prefs.clearSession()
            val intent = Intent(this@SettingsActivity, LoginActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)
            finish()
        }
    }

    private fun syncTrackingStateWithBackend(enabled: Boolean) {
        val token = prefs.authToken ?: return
        lifecycleScope.launch {
            try {
                val api = ApiClient.getApi(prefs.backendUrl)
                api.updateSettings("Bearer $token", UpdateSettingsRequest(smsTrackingEnabled = enabled))
            } catch (_: Exception) {}
        }
    }
}
