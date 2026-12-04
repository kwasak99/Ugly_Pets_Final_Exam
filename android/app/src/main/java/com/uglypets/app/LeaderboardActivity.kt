package com.uglypets.app

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.uglypets.app.databinding.ActivityLeaderboardBinding
class LeaderboardActivity : AppCompatActivity() {
    private lateinit var binding: ActivityLeaderboardBinding
    private val adapter = LeaderboardAdapter()


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Session(this).isSignedIn) {
            goToLogin()
            return
        }
        binding = ActivityLeaderboardBinding.inflate(layoutInflater)
        setContentView(binding.root)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)


        binding.leaderList.layoutManager = LinearLayoutManager(this)
        binding.leaderList.adapter = adapter
    }


    // L1: load current data every time the screen is opened.
    override fun onStart() {
        super.onStart()
        if (::binding.isInitialized) load()
    }


    private fun load() {
        binding.progress.visibility = View.VISIBLE
        binding.messageText.visibility = View.GONE
        ApiClient.getLeaderboard(this, { pets ->
            if (isGone()) return@getLeaderboard
            binding.progress.visibility = View.GONE
            adapter.setItems(pets)
            if (pets.isEmpty()) showMessage("No pets yet.")
        }, { error ->
            if (isGone()) return@getLeaderboard
            binding.progress.visibility = View.GONE
            val message = showApiError(error)
            if (adapter.itemCount == 0) showMessage("$message\n\nGo back and reopen the leaderboard to retry.")
        })
    }


    private fun showMessage(text: String) {
        binding.messageText.text = text
        binding.messageText.visibility = View.VISIBLE
    }


    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}

