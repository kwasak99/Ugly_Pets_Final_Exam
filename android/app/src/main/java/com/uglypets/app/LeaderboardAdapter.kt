package com.uglypets.app

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.squareup.picasso.Picasso
import com.uglypets.app.databinding.ItemLeaderBinding
/** Ranked list: the server already sorted it (votes, then earlier upload), so rank = position. */
class LeaderboardAdapter : RecyclerView.Adapter<LeaderboardAdapter.Holder>() {
    private val items = mutableListOf<Pet>()


    fun setItems(newItems: List<Pet>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }


    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemLeaderBinding.inflate(LayoutInflater.from(parent.context), parent, false))


    override fun getItemCount() = items.size


    override fun onBindViewHolder(holder: Holder, position: Int) {
        val pet = items[position]
        with(holder.binding) {
            rank.text = "#${position + 1}"
            petName.text = pet.name
            voteCount.text = votesLabel(pet.voteCount)
            Picasso.get().load(pet.fullImageUrl)
                .error(android.R.drawable.ic_menu_report_image)
                .fit().centerCrop()
                .into(photo)
        }
    }


    class Holder(val binding: ItemLeaderBinding) : RecyclerView.ViewHolder(binding.root)
}
