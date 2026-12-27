package org.mozilla.geckoview

import org.json.JSONObject

class WebExtension {
    interface PortDelegate {
        fun onPortMessage(message: Any, source: Port)
        fun onDisconnect(source: Port)
    }

    interface MessageDelegate {
        fun onConnect(connected: Port)
    }

    class Port(private val transport: (JSONObject) -> Unit) {
        var delegate: PortDelegate? = null
            private set

        fun setDelegate(value: PortDelegate) {
            delegate = value
        }

        fun postMessage(message: JSONObject) = transport(message)
    }

    var messageDelegate: MessageDelegate? = null
        private set

    fun setMessageDelegate(delegate: MessageDelegate, name: String) {
        messageDelegate = delegate
    }
}
