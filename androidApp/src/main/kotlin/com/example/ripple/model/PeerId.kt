package com.example.ripple.model

/** A person's 16-byte ID, held as 32 lowercase hex characters. */
@JvmInline
value class PeerId(val value: String) {
    init {
        require(isValid(value)) { "PeerId must be 32 lowercase hex characters" }
    }

    fun toBytes(): ByteArray = value.hexToBytes()

    /** Shown until the person's name is known. */
    fun shortId(): String = value.take(8)

    override fun toString(): String = value

    companion object {
        const val SIZE_BYTES = 16

        fun isValid(value: String): Boolean =
            value.length == SIZE_BYTES * 2 && value.all { it in '0'..'9' || it in 'a'..'f' }

        fun fromBytes(bytes: ByteArray): PeerId = PeerId(bytes.toHex())

        fun parseOrNull(text: String): PeerId? {
            val clean = text.trim().lowercase()
            return if (isValid(clean)) PeerId(clean) else null
        }
    }
}

fun ByteArray.toHex(): String = joinToString("") { byte ->
    (byte.toInt() and 0xff).toString(16).padStart(2, '0')
}

fun String.hexToBytes(): ByteArray {
    require(length % 2 == 0) { "Hex text must have an even length" }
    return ByteArray(length / 2) { index -> substring(index * 2, index * 2 + 2).toInt(16).toByte() }
}
