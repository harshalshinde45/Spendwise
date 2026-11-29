package com.spendwise.companion.ui.status

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.work.WorkManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.spendwise.companion.R
import com.spendwise.companion.SpendWiseApp
import com.spendwise.companion.data.api.ApiClient
import com.spendwise.companion.data.model.ImportRequest
import com.spendwise.companion.data.model.UpdateSettingsRequest
import com.spendwise.companion.databinding.ActivityMainBinding
import com.spendwise.companion.ui.adapter.TransactionAdapter
import com.spendwise.companion.ui.auth.LoginActivity
import com.spendwise.companion.ui.permission.PermissionActivity
import com.spendwise.companion.ui.settings.SettingsActivity
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val prefs by lazy { SpendWiseApp.instance.preferencesManager }
    private val adapter = TransactionAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Session check
        if (!prefs.isLoggedIn()) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupUI()
        setupListeners()
    }

    override fun onResume() {
        super.onResume()
        verifyAndReconcilePermissionState()
        refreshRecentTransactionsUI()
        fetchBackendSyncStatus()
    }

    private var isUpdatingSwitch = false

    private fun setupUI() {
        binding.tvUserAccount.text = "Connected as ${prefs.userEmail ?: "SpendWise User"}"
        binding.tvDeviceConnectionStatus.text = "Device Connected • ${Build.MODEL}"

        binding.rvTransactions.layoutManager = LinearLayoutManager(this)
        binding.rvTransactions.adapter = adapter

        binding.swipeRefresh.setOnRefreshListener {
            fetchBackendSyncStatus()
            syncPendingTransactions()
        }
    }

    private fun setupListeners() {
        binding.btnSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        binding.btnSyncNow.setOnClickListener {
            syncPendingTransactions()
        }

        binding.btnEnablePermissionAction.setOnClickListener {
            startActivity(Intent(this, PermissionActivity::class.java))
        }

        // Optional: Open SpendWise Website only when user explicitly taps it
        binding.btnOpenWebsite.setOnClickListener {
            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(prefs.websiteUrl))
                startActivity(intent)
            } catch (_: Exception) {
                Toast.makeText(this, "Unable to open website URL", Toast.LENGTH_SHORT).show()
            }
        }

        binding.switchTracking.setOnCheckedChangeListener { _, isChecked ->
            if (isUpdatingSwitch) return@setOnCheckedChangeListener
            val hasSmsPermission = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECEIVE_SMS
            ) == PackageManager.PERMISSION_GRANTED

            if (isChecked && !hasSmsPermission) {
                isUpdatingSwitch = true
                binding.switchTracking.isChecked = false
                isUpdatingSwitch = false
                startActivity(Intent(this, PermissionActivity::class.java))
                return@setOnCheckedChangeListener
            }

            prefs.isSmsTrackingEnabled = isChecked
            syncTrackingStateWithBackend(isChecked)
            updateStatusCardUI(hasSmsPermission)
        }

        binding.btnDisconnectDevice.setOnClickListener {
            showDisconnectConfirmation()
        }
    }

    private fun showDisconnectConfirmation() {
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.disconnect_confirm_title))
            .setMessage(getString(R.string.disconnect_confirm_message))
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Disconnect") { _, _ ->
                performDisconnect()
            }
            .show()
    }

    private fun performDisconnect() {
        val token = prefs.authToken
        lifecycleScope.launch {
            try {
                if (!token.isNullOrBlank()) {
                    val api = ApiClient.getApi(prefs.backendUrl)
                    api.disconnectDevice("Bearer $token")
                }
            } catch (_: Exception) {
                // Always clear local session and stop background sync even if offline
            } finally {
                WorkManager.getInstance(applicationContext).cancelAllWork()
                prefs.clearSession()
                val intent = Intent(this@MainActivity, LoginActivity::class.java)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                startActivity(intent)
                finish()
            }
        }
    }

    /**
     * Mandatory Section 4 check:
     * Detect permission changes when app resumes.
     * If user revoked permission from Android OS Settings, immediately stop tracking.
     */
    private fun verifyAndReconcilePermissionState() {
        val hasSmsPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECEIVE_SMS
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasSmsPermission && prefs.isSmsTrackingEnabled) {
            // Permission was revoked outside the app
            prefs.isSmsTrackingEnabled = false
            syncTrackingStateWithBackend(false)
        }

        updateStatusCardUI(hasSmsPermission)
    }

    private fun updateStatusCardUI(hasSmsPermission: Boolean) {
        isUpdatingSwitch = true
        binding.switchTracking.isChecked = hasSmsPermission && prefs.isSmsTrackingEnabled
        isUpdatingSwitch = false

        if (!hasSmsPermission) {
            binding.tvStatusBadge.text = "Permission Missing"
            binding.tvStatusBadge.setBackgroundColor(ContextCompat.getColor(this, com.spendwise.companion.R.color.status_amber_bg))
            binding.tvStatusBadge.setTextColor(ContextCompat.getColor(this, com.spendwise.companion.R.color.status_amber))
            binding.btnEnablePermissionAction.visibility = View.VISIBLE
        } else if (prefs.isSmsTrackingEnabled) {
            binding.tvStatusBadge.text = "Active & Monitoring"
            binding.tvStatusBadge.setBackgroundColor(ContextCompat.getColor(this, com.spendwise.companion.R.color.status_green_bg))
            binding.tvStatusBadge.setTextColor(ContextCompat.getColor(this, com.spendwise.companion.R.color.status_green))
            binding.btnEnablePermissionAction.visibility = View.GONE
        } else {
            binding.tvStatusBadge.text = "Tracking Paused"
            binding.tvStatusBadge.setBackgroundColor(ContextCompat.getColor(this, com.spendwise.companion.R.color.status_amber_bg))
            binding.tvStatusBadge.setTextColor(ContextCompat.getColor(this, com.spendwise.companion.R.color.status_amber))
            binding.btnEnablePermissionAction.visibility = View.GONE
        }

        binding.tvTotalImportedCount.text = prefs.totalImportedCount.toString()

        val lastSync = prefs.lastSyncTimestamp
        if (lastSync > 0) {
            val sdf = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
            binding.tvLastSyncTime.text = sdf.format(Date(lastSync))
        } else {
            binding.tvLastSyncTime.text = "Never"
        }
    }

    private fun refreshRecentTransactionsUI() {
        val recent = prefs.getRecentTransactions()
        if (recent.isEmpty()) {
            binding.tvEmptyTransactions.visibility = View.VISIBLE
            binding.rvTransactions.visibility = View.GONE
        } else {
            binding.tvEmptyTransactions.visibility = View.GONE
            binding.rvTransactions.visibility = View.VISIBLE
            adapter.updateData(recent)
        }
    }

    private fun syncPendingTransactions() {
        val pending = prefs.getPendingTransactions()
        val token = prefs.authToken ?: return

        if (pending.isEmpty()) {
            binding.swipeRefresh.isRefreshing = false
            return
        }

        binding.swipeRefresh.isRefreshing = true

        lifecycleScope.launch {
            try {
                val api = ApiClient.getApi(prefs.backendUrl)
                val response = api.importTransactions(
                    "Bearer $token",
                    ImportRequest(
                        deviceId = prefs.deviceId,
                        deviceName = android.os.Build.MODEL,
                        transactions = pending
                    )
                )

                if (response.isSuccessful && response.body() != null) {
                    val result = response.body()!!
                    prefs.clearPendingTransactions(pending.map { it.fingerprint }.toSet())
                    prefs.lastSyncTimestamp = System.currentTimeMillis()
                    prefs.totalImportedCount += result.imported
                    updateStatusCardUI(
                        ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.RECEIVE_SMS
                        ) == PackageManager.PERMISSION_GRANTED
                    )
                }
            } catch (_: Exception) {
                // Will retry on next network connectivity / WorkManager run
            } finally {
                binding.swipeRefresh.isRefreshing = false
            }
        }
    }

    private fun fetchBackendSyncStatus() {
        val token = prefs.authToken ?: return
        lifecycleScope.launch {
            try {
                val api = ApiClient.getApi(prefs.backendUrl)
                val response = api.getSyncStatus("Bearer $token")
                if (response.isSuccessful && response.body() != null) {
                    val status = response.body()!!
                    status.device?.let {
                        prefs.totalImportedCount = it.totalImportedCount
                        binding.tvTotalImportedCount.text = it.totalImportedCount.toString()
                    }
                }
            } catch (_: Exception) {
            } finally {
                binding.swipeRefresh.isRefreshing = false
            }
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
