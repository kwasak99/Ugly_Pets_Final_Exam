package com.uglypets.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.squareup.picasso.Picasso
import com.uglypets.app.databinding.ActivityAddPetBinding

class AddPetActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAddPetBinding
    private var photoUri: Uri? = null

    // P1: the system photo picker (no storage permission needed).
    private val pickPhoto =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                photoUri = uri
                showPreview(uri)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Session(this).isSignedIn) {
            goToLogin()
            return
        }
        binding = ActivityAddPetBinding.inflate(layoutInflater)
        setContentView(binding.root)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        savedInstanceState?.getString(STATE_URI)?.let {
            photoUri = Uri.parse(it)
            showPreview(photoUri!!)
        }

        binding.choosePhotoButton.setOnClickListener {
            pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        binding.uploadButton.setOnClickListener { upload() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        photoUri?.let { outState.putString(STATE_URI, it.toString()) }
    }

    private fun showPreview(uri: Uri) {
        Picasso.get().load(uri).resize(1024, 1024).onlyScaleDown().centerInside()
            .error(android.R.drawable.ic_menu_report_image)
            .into(binding.preview)
    }

    private fun upload() {
        val uri = photoUri
        val name = binding.nameInput.text.toString().trim()
        if (uri == null) return showError("Please choose a photo.")
        if (name.isEmpty()) return showError("Please enter the pet's name.")

        setLoading(true)
        ApiClient.addPet(this, name, uri, {
            if (isGone()) return@addPet
            Toast.makeText(this, "Pet added!", Toast.LENGTH_SHORT).show()
            startActivity(
                Intent(this, FeedActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )
            finish()
        }, { error ->
            if (isGone()) return@addPet
            setLoading(false)
            if (error.unauthorized) showApiError(error) else showError(error.message)
        })
    }

    private fun showError(message: String) {
        binding.errorText.text = message
        binding.errorText.visibility = View.VISIBLE
    }

    private fun setLoading(loading: Boolean) {
        binding.progress.visibility = if (loading) View.VISIBLE else View.GONE
        binding.uploadButton.isEnabled = !loading
        binding.choosePhotoButton.isEnabled = !loading
        if (loading) binding.errorText.visibility = View.GONE
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private companion object {
        const val STATE_URI = "photo_uri"
    }
}
