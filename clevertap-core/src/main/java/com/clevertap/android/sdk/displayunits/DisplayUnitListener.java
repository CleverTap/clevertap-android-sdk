package com.clevertap.android.sdk.displayunits;

import com.clevertap.android.sdk.displayunits.model.CleverTapDisplayUnit;

import java.util.ArrayList;

/**
 * Listener for Display Unit Callbacks
 * <p>
 * Kept in Java on purpose (SDK-6395) so the 8.x bytecode shape stays the same. The parameter is
 * unannotated on purpose, so a Kotlin override compiles whether it declares it as {@code T} or
 * {@code T?}, as 8.x code could. The {@code @param} states whether the SDK can pass {@code null}.
 * Do not convert this file to Kotlin.
 */
public interface DisplayUnitListener {

    /**
     * Provides the list of currently running Display Unit campaigns
     *
     * @param units - list of Display units {@link CleverTapDisplayUnit}; never null or empty
     */
    void onDisplayUnitsLoaded(ArrayList<CleverTapDisplayUnit> units);
}
