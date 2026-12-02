package com.sonchasapps.ilfa_analitics

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform