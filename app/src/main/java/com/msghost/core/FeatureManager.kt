package com.msghost.core

import com.msghost.features.NoSeenFeature
import com.msghost.features.NoTypingFeature
import com.msghost.features.NoStorySeenFeature
import com.msghost.features.MessageLoggerFeature
import com.msghost.features.SpoofVersionFeature
import com.msghost.features.DispatchProbe
import de.robv.android.xposed.callbacks.XC_LoadPackage

object FeatureManager {
    fun init(lpparam: XC_LoadPackage.LoadPackageParam) {
        NoSeenFeature.init(lpparam)
        NoTypingFeature.init(lpparam)
        NoStorySeenFeature.init(lpparam)
        com.msghost.features.StoryControlsFeature.init(lpparam)
        com.msghost.features.StoryDownloadFeature.init(lpparam)
        SpoofVersionFeature.init(lpparam)
        com.msghost.features.CleanLinksFeature.init(lpparam)
        com.msghost.features.AppearOfflineFeature.init(lpparam)
        MessageLoggerFeature.init(lpparam)
        DispatchProbe.init(lpparam)
        ReplyClear.install(lpparam)
    }
}