package com.spendwise.companion.ui.privacy

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.spendwise.companion.databinding.ActivityPrivacyBinding
import com.spendwise.companion.ui.permission.PermissionActivity

class PrivacyActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPrivacyBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPrivacyBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnProceedToPermission.setOnClickListener {
            startActivity(Intent(this, PermissionActivity::class.java))
        }
    }
}
