package com.clevertap.demo.apisurface

import android.os.Parcel
import android.util.Log
import com.clevertap.android.sdk.CTInboxListener
import com.clevertap.android.sdk.CTInboxStyleConfig
import com.clevertap.android.sdk.CleverTapAPI
import com.clevertap.android.sdk.FetchInboxCallback
import com.clevertap.android.sdk.InboxMessageButtonListener
import com.clevertap.android.sdk.InboxMessageListener
import com.clevertap.android.sdk.inbox.CTInboxImageData
import com.clevertap.android.sdk.inbox.CTInboxMessage
import com.clevertap.android.sdk.inbox.CTInboxMessageContent
import com.clevertap.android.sdk.inbox.CTInboxMessageType
import org.json.JSONObject

/**
 * Compile-only coverage of the clevertap-core public API from Kotlin (SDK-6444): App Inbox styling, messages, contents,
 * carousel images, message types and inbox listeners. Not called by the app.
 */
@Suppress("unused")
internal object CoreSurfaceInboxKotlin {

    private const val TAG = "CoreSurfaceInboxKt"

    fun listeners(cleverTap: CleverTapAPI) {
        cleverTap.setCTNotificationInboxListener(
            object : CTInboxListener {
                override fun inboxDidInitialize() {
                    cleverTap.showAppInbox(styleConfig())
                }

                override fun inboxMessagesDidUpdate() {
                    Log.d(TAG, "unread ${cleverTap.getInboxMessageUnreadCount()}")
                }
            },
        )
        cleverTap.setCTInboxMessageListener(
            InboxMessageListener { message, contentPageIndex, buttonIndex ->
                Log.d(TAG, "clicked ${message.messageId} page $contentPageIndex button $buttonIndex")
            },
        )
        cleverTap.setInboxMessageButtonListener(InboxMessageButtonListener { payload -> Log.d(TAG, "button $payload") })
        cleverTap.fetchInbox(FetchInboxCallback { success -> Log.d(TAG, "inbox fetched $success") })
        cleverTap.initializeInbox()
    }

    fun styleConfig(): CTInboxStyleConfig =
        CTInboxStyleConfig().apply {
            navBarTitle = "Messages"
            navBarTitleColor = "#FFFFFF"
            navBarColor = "#2D3E50"
            backButtonColor = "#FFFFFF"
            inboxBackgroundColor = "#F5F5F5"
            firstTabTitle = "All"
            tabs = arrayListOf("Offers", "Updates")
            selectedTabColor = "#0000FF"
            selectedTabIndicatorColor = "#0000FF"
            unselectedTabColor = "#808080"
            tabBackgroundColor = "#FFFFFF"
            noMessageViewText = "No messages yet"
            noMessageViewTextColor = "#000000"
        }

    fun readStyle(style: CTInboxStyleConfig) {
        with(style) {
            Log.d(
                TAG,
                "$navBarTitle $navBarTitleColor $navBarColor $backButtonColor $inboxBackgroundColor $firstTabTitle " +
                    "$selectedTabColor $selectedTabIndicatorColor $unselectedTabColor $tabBackgroundColor " +
                    "$noMessageViewText $noMessageViewTextColor",
            )
            if (isUsingTabs) {
                tabs.orEmpty().forEach { Log.d(TAG, "tab $it") }
            }
        }
        val copy = withParcel { parcel ->
            style.writeToParcel(parcel, style.describeContents())
            parcel.setDataPosition(0)
            CTInboxStyleConfig.CREATOR.createFromParcel(parcel)
        }
        Log.d(TAG, "copied style ${copy.navBarTitle}")
    }

    fun messages(cleverTap: CleverTapAPI) {
        cleverTap.getAllInboxMessages().forEach(::readMessage)
        cleverTap
            .getInboxMessageForId("message-1")
            ?.takeUnless { it.isRead }
            ?.let { cleverTap.markReadInboxMessage(it) }
    }

    fun readMessage(message: CTInboxMessage) {
        with(message) {
            Log.d(
                TAG,
                "$messageId $title $body $imageUrl $actionUrl $bgColor $orientation $campaignId " +
                    "${type ?: "unknown"} $tags $customData ${data.length()} $wzrkParams sent=$date expires=$expires",
            )
            carouselImagesData.forEach { (url, description) -> Log.d(TAG, "image $url ($description)") }
            inboxMessageContents.forEach(::readContent)
            Log.d(TAG, "${carouselImages.filterNotNull().size} carousel images")
        }
    }

    fun readContent(content: CTInboxMessageContent) {
        with(content) {
            Log.d(
                TAG,
                "$title $titleColor $message $messageColor $icon $iconContentDescription $media " +
                    "$mediaContentDescription $posterUrl $contentType $actionUrl",
            )
            when {
                mediaIsImage() || mediaIsGIF() -> Log.d(TAG, "image media")
                mediaIsStreamable() -> Log.d(TAG, "audio=${mediaIsAudio()} video=${mediaIsVideo()}")
            }
            val links = links ?: return
            for (i in 0 until links.length()) {
                val link = links.optJSONObject(i) ?: continue
                Log.d(
                    TAG,
                    "link ${getLinkText(link)} ${getLinkColor(link)} ${getLinkBGColor(link)} ${getLinktype(link)} " +
                        "${getLinkUrl(link)} ${getLinkCopyText(link)} ${getLinkKeyValue(link).orEmpty()} " +
                        "fallback=${isFallbackSettingsEnabled(link)}",
                )
            }
        }
    }

    fun messageFromJson(): CTInboxMessage {
        val message = CTInboxMessage(JSONObject().put("_id", "message-1"))
        val creator = CTInboxMessage.getCREATOR()
        val copy = withParcel { parcel ->
            message.writeToParcel(parcel, message.describeContents())
            parcel.setDataPosition(0)
            CTInboxMessage.CREATOR.createFromParcel(parcel)
        }
        Log.d(TAG, "same creator ${creator === CTInboxMessage.CREATOR}")
        return copy
    }

    fun contentParcel(content: CTInboxMessageContent) {
        val copy = withParcel { parcel ->
            content.writeToParcel(parcel, content.describeContents())
            parcel.setDataPosition(0)
            CTInboxMessageContent.CREATOR.createFromParcel(parcel)
        }
        Log.d(TAG, "copy ${copy.title}")
    }

    fun imageData() {
        val image = CTInboxImageData(url = "https://example.com/a.png", contentDescription = "A red shoe")
        val (url, description) = image
        val blue = image.copy(contentDescription = "A blue shoe")
        val same = image.copy(url, description)
        val text = blue.toString()
        Log.d(TAG, "$text equal=${same.equals(image)} hash=${blue.hashCode()}")
        Log.d(TAG, "${blue.url} ${blue.contentDescription}")
    }

    fun messageTypes() {
        CTInboxMessageType.entries.forEach { type ->
            val wireName = type.toString()
            Log.d(TAG, "${type.name} -> $wireName")
        }
        val all =
            listOf(
                CTInboxMessageType.SimpleMessage,
                CTInboxMessageType.IconMessage,
                CTInboxMessageType.CarouselMessage,
                CTInboxMessageType.CarouselImageMessage,
            )
        Log.d(TAG, "${CTInboxMessageType.values().size} ${CTInboxMessageType.valueOf("SimpleMessage")} $all")
    }

    private inline fun <T> withParcel(block: (Parcel) -> T): T {
        val parcel = Parcel.obtain()
        return try {
            block(parcel)
        } finally {
            parcel.recycle()
        }
    }
}
