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
         * stable… en mi Mi Box lo cambio manualmente a beta"): every TV is put on Stable once
         * ([stableAlreadySet] false); after that, the channel chosen there stays (a TV switched to
         * Beta by hand keeps getting the betas). Since Dec 18 this also covers a TV that never ran a
         * stable version: one off overnight went from 1.16 Beta straight to 1.18 Beta (Sentry, Julio's
         * Mi Box) and stayed on Beta.
         */
        fun resolve(stored: UpdateChannel?, versionName: String, stableAlreadySet: Boolean): UpdateChannel =
            if (!stableAlreadySet) STABLE
            else stored ?: defaultForVersion(versionName)
    }
}
