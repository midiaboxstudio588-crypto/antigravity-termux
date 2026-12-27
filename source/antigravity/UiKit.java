package com.termux.antigravity;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class UiKit {

    public static final int BG_DARK = Color.parseColor("#0B0F17");
    public static final int SURFACE = Color.parseColor("#111827");
    public static final int CARD = Color.parseColor("#182132");
    public static final int CARD_ALT = Color.parseColor("#1E293B");
    public static final int BORDER = Color.parseColor("#263248");
    public static final int TEXT_PRIMARY = Color.parseColor("#F1F5F9");
    public static final int TEXT_SECONDARY = Color.parseColor("#94A3B8");
    public static final int TEXT_MUTED = Color.parseColor("#64748B");
    public static final int ACCENT_CYAN = Color.parseColor("#22D3EE");
    public static final int ACCENT_INDIGO = Color.parseColor("#818CF8");
    public static final int ACCENT_GREEN = Color.parseColor("#10B981");
    public static final int ACCENT_AMBER = Color.parseColor("#F59E0B");
    public static final int ACCENT_RED = Color.parseColor("#EF4444");

    private UiKit() {}

    public static int dp(Context ctx, float dp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, ctx.getResources().getDisplayMetrics()
        ));
    }

    public static GradientDrawable roundRect(int fillColor, int strokeColor, int strokeWidthPx, float radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fillColor);
        d.setCornerRadius(radiusPx);
        if (strokeWidthPx > 0) d.setStroke(strokeWidthPx, strokeColor);
        return d;
    }

    public static GradientDrawable gradientPill(int startColor, int endColor, float radiusPx) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{startColor, endColor});
        d.setCornerRadius(radiusPx);
        return d;
    }

    public static TextView label(Context ctx, String text, float sizeSp, int color, boolean bold) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        tv.setTextColor(color);
        tv.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        return tv;
    }

    public static TextView monoLabel(Context ctx, String text, float sizeSp, int color) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        tv.setTextColor(color);
        tv.setTypeface(Typeface.MONOSPACE);
        return tv;
    }

    public static TextView chip(Context ctx, String text, int bgColor, int textColor, int borderColor) {
        TextView tv = label(ctx, text, 11.5f, textColor, true);
        tv.setPadding(dp(ctx, 10), dp(ctx, 5), dp(ctx, 10), dp(ctx, 5));
        tv.setBackground(roundRect(bgColor, borderColor, dp(ctx, 1), dp(ctx, 14)));
        return tv;
    }

    public static Button primaryButton(Context ctx, String text) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(Color.parseColor("#06131F"));
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        b.setBackground(gradientPill(ACCENT_CYAN, ACCENT_INDIGO, dp(ctx, 12)));
        b.setPadding(dp(ctx, 14), dp(ctx, 8), dp(ctx, 14), dp(ctx, 8));
        b.setMinimumHeight(dp(ctx, 42));
        return b;
    }

    public static Button secondaryButton(Context ctx, String text) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(TEXT_PRIMARY);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        b.setBackground(roundRect(CARD_ALT, BORDER, dp(ctx, 1), dp(ctx, 10)));
        b.setPadding(dp(ctx, 12), dp(ctx, 6), dp(ctx, 12), dp(ctx, 6));
        b.setMinimumHeight(dp(ctx, 40));
        return b;
    }

    public static EditText darkInput(Context ctx, String hint) {
        EditText et = new EditText(ctx);
        et.setHint(hint);
        et.setHintTextColor(TEXT_MUTED);
        et.setTextColor(TEXT_PRIMARY);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        et.setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10));
        et.setBackground(roundRect(BG_DARK, BORDER, dp(ctx, 1), dp(ctx, 10)));
        return et;
    }

    public static LinearLayout card(Context ctx) {
        LinearLayout ll = new LinearLayout(ctx);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setBackground(roundRect(CARD, BORDER, dp(ctx, 1), dp(ctx, 14)));
        int p = dp(ctx, 14);
        ll.setPadding(p, p, p, p);
        return ll;
    }

    public static LinearLayout.LayoutParams lp(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(l, t, r, b);
        return p;
    }

    public static View divider(Context ctx) {
        View v = new View(ctx);
        v.setBackgroundColor(BORDER);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 1)));
        return v;
    }

    public static LinearLayout row(Context ctx) {
        LinearLayout ll = new LinearLayout(ctx);
        ll.setOrientation(LinearLayout.HORIZONTAL);
        ll.setGravity(Gravity.CENTER_VERTICAL);
        return ll;
    }
}
