package com.google.android.material.button;

import android.content.Context;
import android.content.res.ColorStateList;
import android.util.AttributeSet;
import androidx.appcompat.widget.AppCompatButton;
import com.google.android.material.shape.ShapeAppearanceModel;

public class MaterialButton extends AppCompatButton {
    public static final int ICON_GRAVITY_TEXT_START = 2;
    public MaterialButton(Context context) { super(context); }
    public MaterialButton(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); }
    public void setBackgroundTintList(ColorStateList tint) {}
    public void setRippleColor(ColorStateList rippleColor) {}
    public void setStrokeColor(ColorStateList strokeColor) {}
    public void setStrokeWidth(int strokeWidth) {}
    public void setShapeAppearanceModel(ShapeAppearanceModel model) {}
    public void setInsetTop(int insetTop) {}
    public void setInsetBottom(int insetBottom) {}
    public void setIconGravity(int iconGravity) {}
    public void setIconPadding(int iconPadding) {}
    public void setIconSize(int iconSize) {}
    public void setIconResource(int iconResourceId) {}
    public void setIconTint(ColorStateList tint) {}
    public void setCornerRadius(int cornerRadius) {}
    public void setCheckable(boolean checkable) {}
    public void setChecked(boolean checked) {}
}
