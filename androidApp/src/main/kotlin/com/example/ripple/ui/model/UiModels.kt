package com.example.ripple.ui.model

enum class Status(val mark: String, val label: String) {
    Waiting("◷", "Waiting"), Sent("✓", "Sent"), Delivered("✓✓", "Delivered"), Read("✓✓", "Read"),
    Unconfirmed("✓·", "Sent not confirmed"), NotSent("⊘", "Not sent"), Failed("!", "Failed")
}

data class Bubble(
    val text: String, val time: String, val status: Status? = null,
    val id: String = "", val senderId: String = "",
    /** Shown above the message in a group. */
    val sender: String? = null,
) {
    /** Only our own messages have a status. */
    val mine: Boolean get() = status != null
}

/** A person, group or chat in a list. */
data class Person(
    val id: String, val name: String,
    /** A picture, or null to show the first letter. */
    val avatar: Int? = null,
    /** How far away, such as "12m away" or "2 hops away". */
    val distance: String = "",
    val preview: String = "", val time: String = "", val status: Status? = null,
    val unread: Int = 0,
    /** Can be reached now. */
    val near: Boolean = true,
)
