package androidx.appcompat.app;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.widget.Button;

public class AlertDialog extends Dialog implements DialogInterface {
    public AlertDialog(Context context) { super(context); }
    public Button getButton(int whichButton) { return null; }

    public static class Builder {
        public Builder(Context context) {}
        public Builder setTitle(CharSequence title) { return this; }
        public Builder setTitle(int titleId) { return this; }
        public Builder setMessage(CharSequence message) { return this; }
        public Builder setMessage(int messageId) { return this; }
        public Builder setView(android.view.View view) { return this; }
        public Builder setCancelable(boolean cancelable) { return this; }
        public Builder setPositiveButton(CharSequence text, OnClickListener listener) { return this; }
        public Builder setPositiveButton(int textId, OnClickListener listener) { return this; }
        public Builder setNegativeButton(CharSequence text, OnClickListener listener) { return this; }
        public Builder setNegativeButton(int textId, OnClickListener listener) { return this; }
        public Builder setNeutralButton(CharSequence text, OnClickListener listener) { return this; }
        public Builder setNeutralButton(int textId, OnClickListener listener) { return this; }
        public Builder setItems(CharSequence[] items, OnClickListener listener) { return this; }
        public Builder setItems(int itemsId, OnClickListener listener) { return this; }
        public Builder setSingleChoiceItems(CharSequence[] items, int checkedItem, OnClickListener listener) { return this; }
        public Builder setOnDismissListener(OnDismissListener listener) { return this; }
        public Builder setOnCancelListener(OnCancelListener listener) { return this; }
        public AlertDialog create() { return null; }
        public AlertDialog show() { return null; }
    }
}
