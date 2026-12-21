package com.google.android.material.navigation;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.FrameLayout;
import com.google.android.material.badge.BadgeDrawable;
import com.google.android.material.shape.ShapeAppearanceModel;

public class NavigationBarView extends FrameLayout {
    public static final int LABEL_VISIBILITY_LABELED = 1;

    public interface OnItemSelectedListener {
        boolean onNavigationItemSelected(MenuItem item);
    }

    public NavigationBarView(Context context) {
        super(context);
    }

    public Menu getMenu() { return null; }
    public void inflateMenu(int menuRes) {}
    public void setBackgroundColor(int color) {}
    public void setItemIconTintList(ColorStateList tint) {}
    public void setItemTextColor(ColorStateList color) {}
    public void setItemRippleColor(ColorStateList color) {}
    public void setItemActiveIndicatorEnabled(boolean enabled) {}
    public void setItemActiveIndicatorColor(ColorStateList color) {}
    public void setItemActiveIndicatorWidth(int width) {}
    public void setItemActiveIndicatorHeight(int height) {}
    public void setItemActiveIndicatorShapeAppearance(ShapeAppearanceModel shape) {}
    public void setItemTextAppearanceActiveBoldEnabled(boolean enabled) {}
    public void setLabelVisibilityMode(int mode) {}
    public void setItemMinimumHeight(int minHeight) {}
    public void setSelectedItemId(int itemId) {}
    public int getSelectedItemId() { return 0; }
    public void setOnItemSelectedListener(OnItemSelectedListener listener) {}
    public BadgeDrawable getOrCreateBadge(int menuItemId) { return null; }
    public void removeBadge(int menuItemId) {}
}
