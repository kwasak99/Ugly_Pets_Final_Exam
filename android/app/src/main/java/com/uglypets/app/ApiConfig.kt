package com.uglypets.app

/**
 * M6: the ONE place the API base URL is defined. Everything else (Volley calls and
 * Picasso image URLs) is built from this constant.
 *
 *  - Android emulator -> backend on your computer:  http://10.0.2.2:3000
 *  - Physical phone: use your computer's LAN address (and allow it in
 *    res/xml/network_security_config.xml), or an https:// address.
 */
object ApiConfig {
    const val BASE_URL = "http://10.0.2.2:3000"
}
