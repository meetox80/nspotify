package me.kotwicha.nspotify.ui.component

fun time(millis: Long): String = "%d:%02d".format(millis / 60000, millis / 1000 % 60)
