package io.github.falker47.socialviewer.provider.pinterest

/** Pinterest's own oEmbed answer says the Pin does not exist (deleted, private or never was). */
class PinterestPinUnavailableException : IllegalStateException(
    "Pinterest oEmbed reported the Pin as not found",
)
