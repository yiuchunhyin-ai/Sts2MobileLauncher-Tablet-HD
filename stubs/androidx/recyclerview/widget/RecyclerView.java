package androidx.recyclerview.widget;

import android.content.Context;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;

public class RecyclerView extends ViewGroup {
    public RecyclerView(Context context) { super(context); }
    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {}

    public void setLayoutManager(LayoutManager lm) {}
    public LayoutManager getLayoutManager() { return null; }
    public void setAdapter(Adapter<?> adapter) {}
    public Adapter<?> getAdapter() { return null; }
    public void addItemDecoration(ItemDecoration decor) {}
    public void removeItemDecorationAt(int index) {}
    public int getItemDecorationCount() { return 0; }
    public int getChildAdapterPosition(View view) { return -1; }
    public void scrollToPosition(int position) {}

    public static abstract class LayoutManager {}
    public static class State {}
    public static abstract class ItemDecoration {
        public void getItemOffsets(Rect outRect, View view, RecyclerView parent, State state) {}
    }
    public static abstract class Adapter<VH> {
        public int getItemCount() { return 0; }
        public int getItemViewType(int position) { return 0; }
    }
}
