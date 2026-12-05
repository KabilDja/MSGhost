package com.msghost.core

import com.msghost.features.NoStorySeenFeature
import com.msghost.features.MessageLoggerFeature
import com.msghost.features.SpoofVersionFeature
import de.robv.android.xposed.callbacks.XC_LoadPackage

object FeatureManager {
    fun init(lpparam: XC_LoadPackage.LoadPackageParam) {
        GhostHooks.init(lpparam)
        NoStorySeenFeature.init(lpparam)
        com.msghost.features.StoryControlsFeature.init(lpparam)
        com.msghost.features.StoryDownloadFeature.init(lpparam)
        SpoofVersionFeature.init(lpparam)
        com.msghost.features.CleanLinksFeature.init(lpparam)
        com.msghost.features.AppearOfflineFeature.init(lpparam)
        MessageLoggerFeature.init(lpparam)
    }
}