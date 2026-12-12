package com.example.bridge.ui.onboarding;

import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;

/**
 * Represents one slide in the BRIDGE onboarding ViewPager2 carousel.
 */
public class OnboardingPage {

    @StringRes
    private final int titleRes;
    @StringRes
    private final int descriptionRes;
    @DrawableRes
    private final int artRes;
    @DrawableRes
    private final int badgeIconRes;

    public OnboardingPage(int titleRes, int descriptionRes, int artRes, int badgeIconRes) {
        this.titleRes = titleRes;
        this.descriptionRes = descriptionRes;
        this.artRes = artRes;
        this.badgeIconRes = badgeIconRes;
    }

    public int getTitleRes() {
        return titleRes;
    }

    public int getDescriptionRes() {
        return descriptionRes;
    }

    public int getArtRes() {
        return artRes;
    }

    public int getBadgeIconRes() {
        return badgeIconRes;
    }
}
