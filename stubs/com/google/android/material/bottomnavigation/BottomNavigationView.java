package com.google.android.material.bottomnavigation;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.Menu;
import android.widget.FrameLayout;
import com.google.android.material.badge.BadgeDrawable;

public class BottomNavigationView extends FrameLayout {
    public BottomNavigationView(Context context) { super(context); }
    public Menu getMenu() { return null; }
    public BadgeDrawable getOrCreateBadge(int menuItemId) { return null; }
    public void removeBadge(int menuItemId) {}
    public void setItemIconTintList(ColorStateList tint) {}
    public void setItemTextColor(ColorStateList color) {}
    public void setItemRippleColor(ColorStateList color) {}
    public void setItemActiveIndicatorColor(ColorStateList color) {}
    public void setBackgroundColor(int color) {}
}
