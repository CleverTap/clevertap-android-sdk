package com.clevertap.android.sdk.inbox;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RestrictTo;
import androidx.annotation.RestrictTo.Scope;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.RequestOptions;
import com.bumptech.glide.request.target.Target;
import com.clevertap.android.sdk.Constants;
import com.clevertap.android.sdk.Logger;
import com.clevertap.android.sdk.R;
import com.clevertap.android.sdk.Utils;
import java.lang.ref.WeakReference;
import java.text.SimpleDateFormat;
import java.util.Date;

import kotlin.jvm.functions.Function0;
import kotlin.jvm.functions.Function3;

@RestrictTo(Scope.LIBRARY)
public class CTInboxBaseMessageViewHolder extends RecyclerView.ViewHolder {

    private static final int VIDEO_PLACEHOLDER_COLOR = 0xFFDDDDDD;

    Context context;

    LinearLayout ctaLinearLayout, bodyRelativeLayout;

    FrameLayout frameLayout;

    ImageView mediaImage, squareImage, defaultImage;

    RelativeLayout mediaLayout;

    FrameLayout progressBarFrameLayout;

    RelativeLayout relativeLayout, clickLayout;

    private CTInboxMessageContent firstContentItem;

    private CTInboxMessage message;

    private ImageView muteIcon;

    private WeakReference<CTInboxListViewFragment> parentWeakReference;

    private boolean requiresMediaPlayer;
    private ImageView playButton; // declared in the row layouts; null in a layout of the app that has none
    private final Runnable hideProgress = () -> {
        if (progressBarFrameLayout != null) {
            progressBarFrameLayout.setVisibility(View.GONE);
        }
    };

    protected final ImageView readDot;

    CTInboxBaseMessageViewHolder(@NonNull View itemView) {
        super(itemView);
        readDot = itemView.findViewById(R.id.read_circle);
    }

    public boolean addMediaPlayer(
            float currentVolume,
            Function0<Float> muteClick,
            Function3<String, Boolean, Boolean, Void> playMedia,
            View videoSurfaceView
    ) {
        if (!requiresMediaPlayer) {
            return false;
        }
        FrameLayout frameLayout = getLayoutForMediaPlayer();
        if (frameLayout == null) {
            return false;
        }
        frameLayout.removeAllViews();
        frameLayout.setVisibility(View.GONE); // Gets set visible in playerReady

        final Resources resources = context.getResources();
        final DisplayMetrics displayMetrics = resources.getDisplayMetrics();

        int width = 0;
        int height = 0;
        if (CTInboxActivity.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            if (message.getOrientation().equalsIgnoreCase("l")) {
                width = Math.round(this.mediaImage.getMeasuredHeight() * 1.76f);
                height = this.mediaImage.getMeasuredHeight();
            } else if (message.getOrientation().equalsIgnoreCase("p")) {
                height = this.squareImage.getMeasuredHeight();
                //noinspection all
                width = height;
            } else {
                if (this.defaultImage != null) {
                    width = this.defaultImage.getMeasuredWidth();
                    height = this.defaultImage.getMeasuredHeight();
                }
                if (this.defaultImage == null || width == 0 || height == 0) {
                    width = resources.getDisplayMetrics().widthPixels / 2;
                    height = Math.round(width * 0.5625f);
                }
            }
        } else {
            width = resources.getDisplayMetrics().widthPixels;
            if (message.getOrientation().equalsIgnoreCase("l")) {
                height = Math.round(width * 0.5625f);
            } else if (message.getOrientation().equalsIgnoreCase("p")) {
                height = width;
            } else {
                if (this.defaultImage != null) {
                    height = this.defaultImage.getMeasuredHeight();
                }
                if (this.defaultImage == null || height == 0) {
                    height = Math.round(width * 0.5625f);
                }
            }
        }

        videoSurfaceView.setLayoutParams(new FrameLayout.LayoutParams(width, height));

        // The shared player view may still sit in another row; a view can have only one parent.
        final ViewGroup previousParent = (ViewGroup) videoSurfaceView.getParent();
        if (previousParent != null) {
            previousParent.removeView(videoSurfaceView);
        }
        frameLayout.addView(videoSurfaceView);
        frameLayout.setBackgroundColor(Color.parseColor(message.getBgColor()));

        if (progressBarFrameLayout != null) {
            progressBarFrameLayout.removeCallbacks(hideProgress); // a hide queued by playerRemoved() must not win
            swallowTapsOnProgress(); // a tap while the video loads must not open the row's action
            progressBarFrameLayout.setVisibility(View.VISIBLE);
        }
        if (firstContentItem.mediaIsVideo()) {
            muteIcon = new ImageView(context);
            muteIcon.setVisibility(View.GONE);

            // Initial state setup
            setMuteIconState(muteIcon, context, currentVolume);

            // 48dp tap target; 9dp padding keeps the visual icon at 30dp
            int iconSize = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 48, displayMetrics);
            int iconPadding = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 9, displayMetrics);
            muteIcon.setPadding(iconPadding, iconPadding, iconPadding, iconPadding);
            FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(iconSize, iconSize);
            int iconTop = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 4, displayMetrics);
            int iconRight = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 2, displayMetrics);
            layoutParams.setMargins(0, iconTop, iconRight, 0);
            layoutParams.gravity = Gravity.END;
            muteIcon.setLayoutParams(layoutParams);

            View.OnClickListener updateMuteIcon = v -> {
                float volume = muteClick.invoke();
                setMuteIconState(muteIcon, context, volume);
            };
            muteIcon.setOnClickListener(updateMuteIcon);
            frameLayout.addView(muteIcon);
        }

        hidePlayButton();
        playMedia.invoke(firstContentItem.getMedia(), firstContentItem.mediaIsAudio(), firstContentItem.mediaIsVideo());
        return true;
    }

    private void setMuteIconState(ImageView icon, Context context, float volume) {
        boolean isMuted = volume <= 0;
        int drawableRes = isMuted ? R.drawable.ct_volume_off : R.drawable.ct_volume_on;
        // When muted, the action available is "Unmute"; when audible, the action is "Mute"
        int contentDescRes = isMuted ? R.string.ct_unmute_button_content_description
                : R.string.ct_mute_button_content_description;

        icon.setContentDescription(context.getString(contentDescRes));
        icon.setImageDrawable(ResourcesCompat.getDrawable(context.getResources(), drawableRes, null));
    }

    /**
     * Logic for timestamp
     *
     * @param time Epoch date of creation
     * @return String timestamp
     */
    String calculateDisplayTimestamp(long time) {
        long now = System.currentTimeMillis() / 1000;
        long diff = now - time;
        if (diff < 60) {
            return "Just Now";
        } else if (diff > 60 && diff < 59 * 60) {
            return (diff / (60)) + " mins ago";
        } else if (diff > 59 * 60 && diff < 23 * 59 * 60) {
            return diff / (60 * 60) > 1 ? diff / (60 * 60) + " hours ago" : diff / (60 * 60) + " hour ago";
        } else if (diff > 24 * 60 * 60 && diff < 48 * 60 * 60) {
            return "Yesterday";
        } else {
            @SuppressLint("SimpleDateFormat")
            SimpleDateFormat sdf = new SimpleDateFormat("dd MMM");
            return sdf.format(new Date(time * 1000L));
        }
    }

    void configureWithMessage(
            final CTInboxMessage inboxMessage,
            final CTInboxListViewFragment parent,
            final int position
    ) {
        context = parent.getContext();
        parentWeakReference = new WeakReference<>(parent);
        message = inboxMessage;
        firstContentItem = message.getInboxMessageContents().get(0);
        requiresMediaPlayer = firstContentItem.mediaIsStreamable();
        // The list knows which row plays; the row only shows what it is told
        setPlayButtonVisible(!parent.isVideoPlayingIn(this) && !parent.isVideoStartPending());
    }

    int getImageBackgroundColor() {
        return Color.TRANSPARENT;
    }

    /**
     * Shows the placeholder for a video message without a poster: a grey media area for the play button to
     * sit on, with the video drawable of the app or the SDK on it, fitted inside the media area.
     * Set directly rather than through Glide, which rasterises the vector at its 32x18dp intrinsic
     * size and lets the scale type blow that bitmap up into a blurry circle; set as a drawable,
     * the vector redraws sharp at the view's size. The clear() cancels any request still pending
     * from this recycled view's previous message.
     */
    void showVideoPlaceholder(ImageView imageView) {
        Glide.with(imageView.getContext()).clear(imageView);
        imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int drawableId = Utils.getThumbnailImage(context, Constants.VIDEO_THUMBNAIL);
        Drawable icon = drawableId != -1 ? ContextCompat.getDrawable(context, drawableId) : null;
        imageView.setImageDrawable(icon);
        // The row binds the background again, so this grey stays with the placeholder only
        imageView.setBackgroundColor(VIDEO_PLACEHOLDER_COLOR);
    }

    /**
     * Loads the poster of a video message. Until the poster is there, and if it cannot be loaded, the media area
     * shows the same grey as the placeholder of a video without a poster, with the video drawable of the app or the
     * SDK on it. Once the poster is there the area gets back its own background.
     */
    void loadVideoPoster(final ImageView imageView, String posterUrl) {
        final int areaColor = backgroundColorOf(imageView);
        imageView.setBackgroundColor(VIDEO_PLACEHOLDER_COLOR);
        int placeholder = Utils.getThumbnailImage(context, Constants.VIDEO_THUMBNAIL);
        try {
            Glide.with(imageView.getContext())
                    .load(posterUrl)
                    .apply(new RequestOptions().placeholder(placeholder).error(placeholder))
                    .listener(posterListener(imageView, areaColor))
                    .into(imageView);
        } catch (NoSuchMethodError error) {
            Logger.d(
                    "CleverTap SDK requires Glide v4.9.0 or above. Please refer CleverTap Documentation for more info");
            imageView.setBackgroundColor(areaColor);
            Glide.with(imageView.getContext())
                    .load(posterUrl)
                    .into(imageView);
        }
    }

    /** The color that the row gave to the background of [view]; transparent when it gave none. */
    static int backgroundColorOf(View view) {
        Drawable background = view.getBackground();
        return background instanceof ColorDrawable ? ((ColorDrawable) background).getColor() : Color.TRANSPARENT;
    }

    /** Gives the media area its own background back when the poster is there; the error image stays on the grey. */
    RequestListener<Drawable> posterListener(final ImageView imageView, final int areaColor) {
        return new RequestListener<Drawable>() {
            @Override
            public boolean onLoadFailed(@Nullable GlideException e, Object model, Target<Drawable> target,
                    boolean isFirstResource) {
                return false;
            }

            @Override
            public boolean onResourceReady(Drawable resource, Object model, Target<Drawable> target,
                    DataSource dataSource, boolean isFirstResource) {
                imageView.setBackgroundColor(areaColor);
                return false;
            }
        };
    }

    /**
     * The spinner takes the taps while the video loads, so they do not reach the row. It does this with a touch
     * listener and not with setClickable(), so that TalkBack does not stop on it as a clickable without a label.
     */
    @SuppressLint("ClickableViewAccessibility")
    private void swallowTapsOnProgress() {
        progressBarFrameLayout.setOnTouchListener((view, event) -> true);
        ViewCompat.setImportantForAccessibility(progressBarFrameLayout,
                ViewCompat.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    CTInboxListViewFragment getParent() {
        // Null for a row that has not been bound yet
        return parentWeakReference != null ? parentWeakReference.get() : null;
    }

    void hideOneButton(Button mainButton, Button secondaryButton, Button tertiaryButton) {
        tertiaryButton.setVisibility(View.GONE);
        mainButton.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 3));
        secondaryButton.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 3));
        tertiaryButton.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0));
    }

    void showThreeButtons(Button mainButton, Button secondaryButton, Button tertiaryButton) {
        mainButton.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 2));
        secondaryButton.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 2));
        tertiaryButton.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 2));
    }

    void hideTwoButtons(Button mainButton, Button secondaryButton, Button tertiaryButton) {
        secondaryButton.setVisibility(View.GONE);
        tertiaryButton.setVisibility(View.GONE);
        mainButton.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 6));
        secondaryButton.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0));
        tertiaryButton.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0));
    }

    /** Id of the message this holder currently shows, or null before the first bind. */
    @Nullable
    public String getMessageId() {
        return message != null ? message.getMessageId() : null;
    }

    /** Media url of the message this holder currently shows, or null before the first bind. */
    @Nullable
    public String getMediaUrl() {
        return firstContentItem != null ? firstContentItem.getMedia() : null;
    }

    /**
     * The list tells the row whether to show the play button: it is shown for a video row that does not have the
     * player, so the user can start it, and hidden when the list gives the player to the row.
     */
    public void setPlayButtonVisible(boolean visible) {
        if (!visible || mediaLayout == null || !requiresMediaPlayer
                || firstContentItem == null || !firstContentItem.mediaIsVideo()
                || message == null || message.getMessageId() == null || !hasVideoPlayer()) {
            hidePlayButton();
            return;
        }
        if (playButton != null) {
            playButton.setVisibility(View.VISIBLE);
        }
    }

    /** Takes the play button that the row layout declares and makes it start the row. */
    void bindPlayButton(@Nullable ImageView button) {
        playButton = button;
        if (button != null) {
            button.setOnClickListener(v -> {
                CTInboxListViewFragment parent = getParent();
                if (parent != null) {
                    parent.onPlayButtonClicked(this);
                }
            });
        }
    }

    /** Without ExoPlayer or Media3 the list has no player, so a play button could not do anything. */
    private boolean hasVideoPlayer() {
        CTInboxListViewFragment parent = getParent();
        return parent != null && parent.haveVideoPlayerSupport;
    }

    private void hidePlayButton() {
        if (playButton != null) {
            playButton.setVisibility(View.GONE);
        }
    }

    /** The media area of the row (poster, placeholder and player), or null when the row has none. */
    public View getMediaView() {
        return mediaLayout;
    }

    /** True while the middle of the media area, where the play button sits, is on screen. */
    public boolean isMediaVisible() {
        if (mediaLayout == null || mediaLayout.getHeight() == 0) {
            return false;
        }
        Rect visible = new Rect();
        if (!mediaLayout.getLocalVisibleRect(visible)) {
            return false;
        }
        int middle = mediaLayout.getHeight() / 2;
        return visible.top <= middle && middle <= visible.bottom;
    }

    public boolean needsMediaPlayer() {
        return requiresMediaPlayer;
    }

    public void playerBuffering() {
        if (progressBarFrameLayout != null) {
            progressBarFrameLayout.removeCallbacks(hideProgress);
            progressBarFrameLayout.setVisibility(View.VISIBLE);
        }
    }

    public void playerReady() {
        FrameLayout frameLayout = getLayoutForMediaPlayer();
        frameLayout.setVisibility(View.VISIBLE);
        if (muteIcon != null) {
            muteIcon.setVisibility(View.VISIBLE);
        }
        if (progressBarFrameLayout != null) {
            progressBarFrameLayout.setVisibility(View.GONE);
        }
    }

    public void playerRemoved() {
        // .post here is imp
        if (progressBarFrameLayout != null) {
            progressBarFrameLayout.post(hideProgress);
        }
        if (muteIcon != null) {
            muteIcon.post(() -> muteIcon.setVisibility(View.GONE));
        }
        FrameLayout frameLayout = getLayoutForMediaPlayer();
        if (frameLayout != null) {
            frameLayout.removeAllViews();
            // playerReady() left it VISIBLE; nothing else hides it until the next bind.
            frameLayout.setVisibility(View.GONE);
        }
        CTInboxListViewFragment parent = getParent();
        setPlayButtonVisible(parent == null || !parent.isVideoStartPending());
    }

    String getImageContentDescription(Context context, CTInboxMessage inboxMessage, int position) {
        String desc = inboxMessage.getInboxMessageContents().get(position).getMediaContentDescription();
        if (desc == null || desc.isEmpty()) {
            desc = context.getString(R.string.ct_inbox_image_content_description) + " " + (position + 1);
        }
        return desc;
    }

    void setDots(ImageView[] dots, int dotsCount, Context appContext, LinearLayout sliderDots) {
        for (int k = 0; k < dotsCount; k++) {
            dots[k] = new ImageView(appContext);
            dots[k].setVisibility(View.VISIBLE);
            dots[k].setImageDrawable(
                    ResourcesCompat.getDrawable(appContext.getResources(), R.drawable.ct_unselected_dot, null));
            ViewCompat.setImportantForAccessibility(dots[k], ViewCompat.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            params.setMargins(8, 6, 4, 6);
            params.gravity = Gravity.CENTER;
            if (sliderDots.getChildCount() < dotsCount) {
                sliderDots.addView(dots[k], params);
            }
        }
    }

    public boolean shouldAutoPlay() {
        return firstContentItem.mediaIsVideo();
    }

    private FrameLayout getLayoutForMediaPlayer() {
        return frameLayout;
    }

    protected void markItemAsRead(final CTInboxMessage inboxMessage,
            final int position) {
        Runnable runnable = new Runnable() {
            @Override
            public void run() {
                final CTInboxListViewFragment parent = getParent();
                if (parent != null) {
                    Activity activity = parent.getActivity();
                    if (activity == null) {
                        return;
                    }
                    activity.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            // The holder may have been rebound to a different message while this
                            // timer was pending (list refresh or recycling); the rebind schedules
                            // its own timer, so this stale one must do nothing.
                            if (message != inboxMessage) {
                                Logger.v("markItemAsRead: holder rebound (timer for [" + inboxMessage.getMessageId()
                                        + "], now showing [" + (message != null ? message.getMessageId() : "null")
                                        + "]) — skipping stale mark-read");
                                return;
                            }
                            if (readDot.getVisibility() == View.VISIBLE) {
                                parent.didShow(null, inboxMessage);
                            }
                            readDot.setVisibility(View.GONE);
                            inboxMessage.setRead(true);
                        }
                    });
                }
            }
        };
        Handler handler = new Handler();
        handler.postDelayed(runnable, 2000);
    }
}
