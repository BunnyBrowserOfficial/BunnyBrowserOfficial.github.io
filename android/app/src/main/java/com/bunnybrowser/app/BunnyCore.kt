package com.bunnybrowser.app

object BunnyCore {
    init {
        System.loadLibrary("bunny_core")
    }

    external fun normalizeUrl(input: String): String
    external fun isBlocked(host: String): Boolean
}
