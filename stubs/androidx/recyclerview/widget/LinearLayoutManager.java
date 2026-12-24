package androidx.recyclerview.widget;

import android.content.Context;

public class LinearLayoutManager extends RecyclerView.LayoutManager {
    public LinearLayoutManager(Context context) {}
    public int findFirstVisibleItemPosition() { return 0; }
    public android.view.View findViewByPosition(int position) { return null; }
    public void scrollToPositionWithOffset(int position, int offset) {}
}
