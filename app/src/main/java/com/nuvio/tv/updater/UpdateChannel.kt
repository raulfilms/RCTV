package com.nuvio.tv.updater

enum class UpdateChannel(val storedValue: String) {
    STABLE("stable"),
    BETA("beta");

    companion object {
        fun fromStoredValue(value: String?): UpdateChannel? = entries.firstOrNull {
            it.storedValue.equals(value, ignoreCase = true)
        }

        fun defaultForVersion(versionName: String): UpdateChannel =
            if (VersionUtils.isPrerelease(versionName)) BETA else STABLE

        /**
         * RCTV (owner, Dec 16 2026: "cuando le dé update a esta versión todas las apps se pongan en
         * stable… en mi Mi Box lo cambio manualmente a beta"): the first stable version a TV runs puts
         * it on Stable, once ([stableAlreadySet] false); after that, the channel chosen there stays
         * (a TV switched to Beta by hand keeps getting the betas).
         */
        fun resolve(stored: UpdateChannel?, versionName: String, stableAlreadySet: Boolean): UpdateChannel =
            if (!stableAlreadySet && !VersionUtils.isPrerelease(versionName)) STABLE
            else stored ?: defaultForVersion(versionName)
    }
}
