package com.kdt.mcgui;

import android.content.*;
import android.graphics.*;
import android.util.*;

import androidx.core.content.res.ResourcesCompat;

import git.artdeell.mojo.R;
import git.artdeell.mojo.utils.UiAnim;

public class MineButton extends androidx.appcompat.widget.AppCompatButton {
	
	public MineButton(Context ctx) {
		this(ctx, null);
	}
	
	public MineButton(Context ctx, AttributeSet attrs) {
		super(ctx, attrs);
		init();
	}

	public void init() {
		setTypeface(ResourcesCompat.getFont(getContext(), R.font.noto_sans_bold));
		setBackground(ResourcesCompat.getDrawable(getResources(), R.drawable.mine_button_background, null));
		setTextSize(TypedValue.COMPLEX_UNIT_PX, getResources().getDimensionPixelSize(R.dimen._13ssp));
		setTextColor(new android.content.res.ColorStateList(
				new int[][]{new int[]{-android.R.attr.state_enabled}, new int[]{}},
				new int[]{getResources().getColor(R.color.secondary_text), getResources().getColor(R.color.on_accent)}));
	}

	@Override
	public void setPressed(boolean pressed) {
		boolean changed = pressed != isPressed();
		super.setPressed(pressed);
		if(changed) UiAnim.animatePress(this, pressed);
	}

}
