package com.uglypets.app

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.squareup.picasso.Picasso
import com.uglypets.app.databinding.ItemPetBinding

/** The feed list (P3) with a vote button on each entry (V1). */
class PetAdapter(private val onVote: (Pet) -> Unit) : RecyclerView.Adapter<PetAdapter.Holder>() {
    private val items = mutableListOf<Pet>()
    private val voting = mutableSetOf<Int>()


    fun setItems(newItems: List<Pet>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }


    /** V3: swap in the server's updated pet so the count changes without a refresh. */
    fun update(pet: Pet) {
        val index = items.indexOfFirst { it.id == pet.id }
        if (index >= 0) {
            items[index] = pet
            notifyItemChanged(index)
        }
    }


    fun setVoting(petId: Int, inFlight: Boolean) {
        if (inFlight) voting.add(petId) else voting.remove(petId)
        val index = items.indexOfFirst { it.id == petId }
        if (index >= 0) notifyItemChanged(index)
    }


    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemPetBinding.inflate(LayoutInflater.from(parent.context), parent, false))


    override fun getItemCount() = items.size


    override fun onBindViewHolder(holder: Holder, position: Int) {
        val pet = items[position]
        with(holder.binding) {
            petName.text = pet.name
            ownerName.text = "by ${pet.ownerUsername}"
            voteCount.text = votesLabel(pet.voteCount)
            voteButton.isEnabled = pet.id !in voting
            voteButton.setOnClickListener { onVote(pet) }
            Picasso.get().load(pet.fullImageUrl)
                .error(android.R.drawable.ic_menu_report_image)
                .fit().centerCrop()
                .into(photo)
        }
    }


    class Holder(val binding: ItemPetBinding) : RecyclerView.ViewHolder(binding.root)
}