package com.nuvio.tv.ui.screens.livetv

import com.nuvio.tv.data.local.LiveTvDataStore
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * RCTV (owner): the provider's channel list for the player (which isn't made by Hilt): read again
 * when every version of a channel failed (the provider may have changed it).
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface LiveTvListEntryPoint {
    fun guideLoader(): LiveTvGuideLoader
    fun liveTvDataStore(): LiveTvDataStore
}
