package com.glintbox.app.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object OnboardingRoute

@Serializable
data object HomeRoute

@Serializable
data class ViewerRoute(val startIndex: Int, val savedMode: Boolean)

@Serializable
data object AboutRoute

@Serializable
data object PrivacyRoute

@Serializable
data object TrashRoute

@Serializable
data class TrimRoute(val uri: String, val name: String)

@Serializable
data object TextStatusRoute

@Serializable
data class CollageRoute(val uris: List<String>)

@Serializable
data class SplitRoute(val uri: String)

/** [tool] is a [com.glintbox.app.ui.tools.QuickTool] name. */
@Serializable
data class QuickToolRoute(val tool: String, val uri: String)

@Serializable
data class StickerRoute(val uri: String? = null)

@Serializable
data object SupportRoute

@Serializable
data object StorageRoute

@Serializable
data class MixerRoute(val uris: List<String>)

@Serializable
data class PhotoEditRoute(val uri: String)

@Serializable
data class VideoEditRoute(val uri: String)
