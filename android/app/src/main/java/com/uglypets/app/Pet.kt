package com.uglypets.app

import org.json.JSONObject

data class Pet(
    val id: Int,
    val name: String,
    val imageUrl: String,
    val ownerUsername: String,
    val voteCount: Int,
    val createdAt: String,
) {
    val fullImageUrl: String get() = ApiConfig.BASE_URL + imageUrl

    companion object {
        fun fromJson(o: JSONObject) = Pet(
            id = o.getInt("id"),
            name = o.getString("name"),
            imageUrl = o.getString("imageUrl"),
            ownerUsername = o.getJSONObject("owner").getString("username"),
            voteCount = o.getInt("voteCount"),
            createdAt = o.getString("createdAt"),
        )
    }
}
