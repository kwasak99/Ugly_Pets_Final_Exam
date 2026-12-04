package com.uglypets.app

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.uglypets.app.databinding.ActivityLoginBinding
class LoginActivity : AppCompatActivity() {
    private lateinit var binding: ActivityLoginBinding
    private lateinit var session: Session


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        session = Session(this)


        // A3: stay signed in until the user signs out.
        if (session.isSignedIn) {
            openFeed()
            return
        }


        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)


        binding.signInButton.setOnClickListener {
            submit { u, p, ok, err -> ApiClient.login(this, u, p, ok, err) }
        }
        binding.registerButton.setOnClickListener {
            submit { u, p, ok, err -> ApiClient.register(this, u, p, ok, err) }
        }
    }


    private fun submit(
        call: (String, String, (String, String) -> Unit, (ApiError) -> Unit) -> Unit,
    ) {
        val username = binding.usernameInput.text.toString().trim()
        val password = binding.passwordInput.text.toString()
        setLoading(true)
        call(username, password, { token, name ->
            if (isGone()) return@call
            session.save(token, name)
            openFeed()
        }, { error ->
            if (isGone()) return@call
            setLoading(false)
            // Show the API's own message (e.g. "That username is already taken.").
            binding.errorText.text = error.message
            binding.errorText.visibility = View.VISIBLE
        })
    }


    private fun setLoading(loading: Boolean) {
        binding.progress.visibility = if (loading) View.VISIBLE else View.GONE
        binding.signInButton.isEnabled = !loading
        binding.registerButton.isEnabled = !loading
        if (loading) binding.errorText.visibility = View.GONE
    }


    private fun openFeed() {
        startActivity(Intent(this, FeedActivity::class.java))
        finish()
    }
}
