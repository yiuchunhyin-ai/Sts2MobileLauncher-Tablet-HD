package androidx.recyclerview.widget;

import android.content.Context;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;

public class RecyclerView extends ViewGroup {
    public static final int NO_POSITION = -1;

    public RecyclerView(Context context) { super(context); }
    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {}

    public void setLayoutManager(LayoutManager lm) {}
    public LayoutManager getLayoutManager() { return null; }
    public void setAdapter(Adapter<?> adapter) {}
    public Adapter<?> getAdapter() { return null; }
    public void setItemAnimator(ItemAnimator animator) {}
    public void setItemViewCacheSize(int size) {}
    public RecycledViewPool getRecycledViewPool() { return null; }
    public void addItemDecoration(ItemDecoration decor) {}
    public void removeItemDecorationAt(int index) {}
    public int getItemDecorationCount() { return 0; }
    public int getChildAdapterPosition(View view) { return -1; }
    public ViewHolder getChildViewHolder(View child) { return null; }
    public void scrollToPosition(int position) {}

    public static class LayoutParams extends ViewGroup.MarginLayoutParams {
        public LayoutParams(int width, int height) { super(width, height); }
    }
    public static abstract class LayoutManager {}
    public static class State {}
    public static abstract class ItemAnimator {}
    public static class RecycledViewPool {
        public void setMaxRecycledViews(int viewType, int max) {}
    }
    public static abstract class ItemDecoration {
        public void getItemOffsets(Rect outRect, View view, RecyclerView parent, State state) {}
    }
    public static abstract class ViewHolder {
        public final View itemView;
        public ViewHolder(View itemView) { this.itemView = itemView; }
    }
    public static abstract class Adapter<VH> {
        public VH onCreateViewHolder(ViewGroup parent, int viewType) { return null; }
        public void onBindViewHolder(VH holder, int position) {}
        public int getItemCount() { return 0; }
        public int getItemViewType(int position) { return 0; }
        public long getItemId(int position) { return -1L; }
        public void setHasStableIds(boolean hasStableIds) {}
        public final void notifyDataSetChanged() {}
        public final void notifyItemChanged(int position) {}
    }
}
