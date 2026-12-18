package com.google.android.material.navigationrail;

import android.content.Context;
import android.view.Menu;
import android.view.ViewGroup;

public class NavigationRailView extends ViewGroup {
    public NavigationRailView(Context context) { super(context); }
    public Menu getMenu() { return null; }
    public void setItemMinimumHeight(int minHeight) {}
    public void inflateMenu(int menuRes) {}
    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {}
}
