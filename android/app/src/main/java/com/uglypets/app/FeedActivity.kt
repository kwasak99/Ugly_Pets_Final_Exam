package com.uglypets.app

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.uglypets.app.databinding.ActivityFeedBinding

class FeedActivity : AppCompatActivity() {
    private lateinit var binding: ActivityFeedBinding
    private val adapter = PetAdapter { pet -> vote(pet) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Session(this).isSignedIn) { // A4: nothing here without an account
            goToLogin()
            return
        }
        binding = ActivityFeedBinding.inflate(layoutInflater)
        setContentView(binding.root)
        title = "Ugly Pets"

        binding.petList.layoutManager = LinearLayoutManager(this)
        binding.petList.adapter = adapter

        binding.addPetButton.setOnClickListener {
            startActivity(Intent(this, AddPetActivity::class.java))
        }
        binding.leaderboardButton.setOnClickListener {
            startActivity(Intent(this, LeaderboardActivity::class.java))
        }
        binding.signOutButton.setOnClickListener { goToLogin() }
    }

    // Reload every time the feed becomes visible, so a pet just added shows up.
    override fun onStart() {
        super.onStart()
        if (::binding.isInitialized) loadFeed()
    }

    private fun loadFeed() {
        binding.progress.visibility = View.VISIBLE
        binding.messageText.visibility = View.GONE
        ApiClient.getFeed(this, { pets ->
            if (isGone()) return@getFeed
            binding.progress.visibility = View.GONE
            adapter.setItems(pets)
            if (pets.isEmpty()) showMessage("No pets yet. Add the first one!")
        }, { error ->
            if (isGone()) return@getFeed
            binding.progress.visibility = View.GONE
            val message = showApiError(error)
            if (adapter.itemCount == 0) showMessage("$message\n\nOpen the screen again to retry.")
        })
    }

    private fun vote(pet: Pet) {
        adapter.setVoting(pet.id, true)
        ApiClient.vote(this, pet.id, { updated ->
            adapter.setVoting(pet.id, false)
            adapter.update(updated)
        }, { error ->
            adapter.setVoting(pet.id, false)
            showApiError(error)
        })
    }

    private fun showMessage(text: String) {
        binding.messageText.text = text
        binding.messageText.visibility = View.VISIBLE
    }
}
