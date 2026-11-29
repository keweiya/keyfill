package com.mugua.keyfill;

import android.content.Context;
import android.service.autofill.InlinePresentation;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.reflect.Method;

/**
 * Restyles the inline autofill chip from a single row ("domain account") into two rows
 * ("domain" above "account").
 *
 * <p>All autofill providers build their inline chip through the platform renderer that lives in
 * {@code android.ext.services} ({@code InlineSuggestionRenderServiceImpl}). The chip view is
 * inflated there from {@code androidx.autofill.inline.v1.InlineSuggestionUi}, whose layout is a
 * horizontal {@link LinearLayout} holding the start icon, the title and the subtitle. Because the
 * view is created in that process, that is the only place where the layout can be rearranged.</p>
 */
final class InlineChipStack {
    private static final String RENDERER_CLASS =
            "android.ext.services.autofill.InlineSuggestionRenderServiceImpl";
    private static final String EXTERNAL_SERVICES = "android.ext.services";

    private InlineChipStack() {
    }

    static boolean handles(String packageName) {
        return EXTERNAL_SERVICES.equals(packageName);
    }

    static void install(AutofillModule module, ClassLoader loader) {
        try {
            Class<?> renderer = Class.forName(RENDERER_CLASS, false, loader);
            Method render = renderer.getDeclaredMethod("onRenderSuggestion",
                    InlinePresentation.class, int.class, int.class);
            module.hook(render).intercept(chain -> {
                Object rendered = chain.proceed();
                if (!(rendered instanceof View view)) {
                    return rendered;
                }
                try {
                    return stack(view);
                } catch (RuntimeException failure) {
                    AutofillModule.log("Inline chip stack failed: "
                            + failure.getClass().getSimpleName());
                    return rendered;
                }
            });
            AutofillModule.log("Inline chip stack hook ready");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            AutofillModule.log("Inline chip stack unavailable: " + failure.getClass().getSimpleName());
        }
    }

    private static View stack(View view) {
        if (!(view instanceof LinearLayout root) || root.getOrientation() != LinearLayout.HORIZONTAL) {
            return view;
        }
        TextView title = null;
        TextView subtitle = null;
        for (int i = 0; i < root.getChildCount(); i++) {
            View child = root.getChildAt(i);
            if (child instanceof TextView text && text.getVisibility() == View.VISIBLE
                    && !TextUtils.isEmpty(text.getText())) {
                if (title == null) {
                    title = text;
                } else {
                    subtitle = text;
                    break;
                }
            }
        }
        if (title == null || subtitle == null) {
            return view;
        }
        Context context = root.getContext();
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_VERTICAL);
        int insertAt = root.indexOfChild(title);
        root.removeView(title);
        root.removeView(subtitle);
        // A 40dp chip leaves room for roughly 34dp of text: 13sp + 11sp fits at any font scale
        // that the IME can still display without cropping.
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        column.addView(title, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        column.addView(subtitle, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMarginStart(Math.round(4 * context.getResources().getDisplayMetrics().density));
        root.addView(column, Math.max(0, Math.min(insertAt, root.getChildCount())), params);
        AutofillModule.log("Inline chip stacked: " + title.getText() + " / " + subtitle.getText());
        return view;
    }
}
