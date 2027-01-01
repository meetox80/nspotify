package me.kotwicha.nspotify.model

enum class FieldType(val wire: String) {
    Text("text"),
    Password("password"),
    Number("number"),
    Phone("tel"),
    Code("code"),
    Checkbox("checkbox");

    companion object {
        fun of(wire: String): FieldType = entries.firstOrNull { it.wire == wire } ?: Text
    }
}

data class Field(val id: String, val type: FieldType, val label: String, val checked: Boolean, val length: Int)

data class Action(val id: String, val label: String, val primary: Boolean, val minor: Boolean)

data class Form(
    val title: String,
    val text: List<String>,
    val errors: List<String>,
    val fields: List<Field>,
    val actions: List<Action>,
    val captcha: Boolean,
)
