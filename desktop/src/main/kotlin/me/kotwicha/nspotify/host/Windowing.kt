package me.kotwicha.nspotify.host

import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.ValueLayout

object Windowing {
    private val reparenting = listOf("gnome", "kde", "xfce", "cinnamon", "mate", "lxqt", "lxde", "budgie", "pantheon")

    fun prepare() {
        val desktop = System.getenv("XDG_CURRENT_DESKTOP").orEmpty().lowercase().split(':', '-')
        if (desktop.none { it in reparenting }) export("_JAVA_AWT_WM_NONREPARENTING", "1")
    }

    private fun export(name: String, value: String) {
        val linker = Linker.nativeLinker()
        val setenv = linker.downcallHandle(
            linker.defaultLookup().find("setenv").orElseThrow(),
            FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_INT),
        )
        Arena.ofConfined().use { arena ->
            setenv.invokeWithArguments(arena.allocateFrom(name), arena.allocateFrom(value), 0)
        }
    }
}
