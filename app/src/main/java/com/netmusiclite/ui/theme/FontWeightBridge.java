package com.netmusiclite.ui.theme;

import android.content.Context;

import androidx.compose.ui.text.font.AndroidFontLoader;
import androidx.compose.ui.text.font.AndroidFontResolveInterceptor;
import androidx.compose.ui.text.font.FontFamily;
import androidx.compose.ui.text.font.FontFamilyResolverImpl;
import androidx.compose.ui.text.font.FontListFontFamilyTypefaceAdapter;
import androidx.compose.ui.text.font.FontWeightAdjustmentHelper;
import androidx.compose.ui.text.font.PlatformFontFamilyTypefaceAdapter;
import androidx.compose.ui.text.font.TypefaceRequestCache;

public final class FontWeightBridge {
    private FontWeightBridge() {
    }

    public static FontFamily.Resolver shiftedResolver(Context context, int userShift) {
        int systemAdjust = FontWeightAdjustmentHelper.INSTANCE.getFontWeightAdjustment(context);
        return new FontFamilyResolverImpl(
                new AndroidFontLoader(context),
                new AndroidFontResolveInterceptor(systemAdjust + userShift),
                new TypefaceRequestCache(),
                new FontListFontFamilyTypefaceAdapter(),
                new PlatformFontFamilyTypefaceAdapter());
    }
}
