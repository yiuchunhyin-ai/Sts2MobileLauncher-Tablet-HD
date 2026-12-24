package com.google.android.material.bottomnavigation;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.Menu;
import android.widget.FrameLayout;
import com.google.android.material.badge.BadgeDrawable;
import com.google.android.material.navigation.NavigationBarView;

public class BottomNavigationView extends FrameLayout {
    public BottomNavigationView(Context context) { super(context); }
    public Menu getMenu() { return null; }
    public void inflateMenu(int menuRes) {}
    public void setSelectedItemId(int itemId) {}
    public void setOnItemSelectedListener(NavigationBarView.OnItemSelectedListener listener) {}
    public void setLabelVisibilityMode(int labelVisibilityMode) {}
    public void setItemActiveIndicatorEnabled(boolean enabled) {}
    public BadgeDrawable getOrCreateBadge(int menuItemId) { return null; }
    public void removeBadge(int menuItemId) {}
    public void setItemIconTintList(ColorStateList tint) {}
    public void setItemTextColor(ColorStateList color) {}
    public void setItemRippleColor(ColorStateList color) {}
    public void setItemActiveIndicatorColor(ColorStateList color) {}
    public void setBackgroundColor(int color) {}
}
