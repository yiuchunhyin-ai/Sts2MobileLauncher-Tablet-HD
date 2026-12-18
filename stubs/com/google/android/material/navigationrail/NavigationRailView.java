package com.google.android.material.navigationrail;

import android.content.Context;
import android.view.Menu;
import android.widget.FrameLayout;
import com.google.android.material.badge.BadgeDrawable;

public class NavigationRailView extends FrameLayout {
    public NavigationRailView(Context context) { super(context); }
    public Menu getMenu() { return null; }
    public void setItemMinimumHeight(int minHeight) {}
    public void inflateMenu(int menuRes) {}
    public BadgeDrawable getOrCreateBadge(int menuItemId) { return null; }
    public void removeBadge(int menuItemId) {}
}
