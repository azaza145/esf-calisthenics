package com.esf.calisthenics.core.domain.growth

import com.esf.calisthenics.core.domain.arena.SealKey

/**
 * Signs the links athletes send each other (friend, club, event, challenge) with their phone's own key, the one that signs
 * passports. A signature shows that nothing was changed on the way and that two links come from the same phone. It can't show
 * whose phone that is, nor that what it says is true: the app remembers the first phone and asks when another one uses the name.
 */
class LinkSeal(private val key: SealKey) {
    /** [by]: the phone that wrote it, "" when it isn't signed. [changed]: it was signed, and is not what was signed any more. */
    data class Opened(val text: String, val by: String = "", val changed: Boolean = false)

    /** This phone, as others know it. "" when its key store doesn't work: links then go out unsigned rather than not at all. */
    val mine: String by lazy { runCatching { short(key.public) }.getOrDefault("") }

    /** Signs the link in [message], and leaves the words around it as they are. */
    fun seal(message: String): String = runCatching {
        val link = LINK.find(message) ?: return message
        val signed = "${link.value}$BY$mine"
        if (mine.isEmpty()) message else message.replaceRange(link.range, "$signed$SIGNATURE${key.sign(signed)}")
    }.getOrDefault(message)

    /** The first link in [text], without its signature, for the one who reads what it says. */
    fun open(text: String): Opened {
        val link = LINK.find(text)?.value ?: return Opened(text)
        if (BY !in link && SIGNATURE !in link) return Opened(link)
        val signed = link.substringBeforeLast(SIGNATURE, "")
        val by = signed.substringAfterLast(BY, "")
        val plain = signed.substringBeforeLast(BY, "")
        val good = by.isNotEmpty() && plain.isNotEmpty() && verify(by, signed, link.substringAfterLast(SIGNATURE))
        return if (good) Opened(plain, by) else Opened(link, changed = true)
    }

    fun sign(text: String): String = runCatching { key.sign(text) }.getOrDefault("")
    fun verify(by: String, text: String, signature: String): Boolean = key.verify(long(by), text, signature)

    companion object {
        const val CHANGED = "This link was changed or cut after it was sent, so nothing was taken from it. Ask for the message again and copy all of it."
        private const val BY = "&y="
        private const val SIGNATURE = "&z="
        private val LINK = Regex("${ChallengeLink.SCHEME}://\\S+")
        /** Every P-256 key begins with these same 27 bytes. Links are shorter without them. */
        private const val SAME_FOR_ALL = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE"
        private const val SHORT = 86

        fun short(public: String) = public.removePrefix(SAME_FOR_ALL)
        private fun long(key: String) = if (key.length == SHORT) SAME_FOR_ALL + key else key
    }
}
