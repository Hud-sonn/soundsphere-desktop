package com.soundsphere.desktop.account

/** The server and its second address. `-Dsoundsphere.apiUrl` replaces both, to test against a local server. */
fun soundsphereServerUrls(): List<String> =
    System.getProperty("soundsphere.apiUrl")?.let(::listOf)
        ?: listOf("https://api.soundsphere.name.ng", "https://soundsphere-auth.onrender.com")
