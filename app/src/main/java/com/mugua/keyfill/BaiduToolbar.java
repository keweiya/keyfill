package com.mugua.keyfill;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.inputmethodservice.InputMethodService;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupWindow;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** Hosts the inline autofill row inside Baidu IME's CandFrameAgent. */
@SuppressLint("ViewConstructor")
final class BaiduToolbar extends LinearLayout implements ImeToolbar, ViewTreeObserver.OnPreDrawListener {
    private static volatile Object activeCandHandler;
    private static volatile boolean inlineVisible;
    private static volatile int clipRightPx;
    private static final ThreadLocal<Integer> savedCanvasDepth = ThreadLocal.withInitial(() -> -1);

    private final InputMethodService service;
    private final ViewGroup candidate;
    private final boolean xiaomiOem;
    private final Method getCandWrapper;
    private final Method getKeymapViewManager;
    private final Method getSmartPredictor;
    private final Method isStandardCandOn;
    private final Method isHardKeyboardCandState;
    private final Method isSearchServiceOn;
    private final Method hasSceneOn;
    private final Method globalIsFloating;
    private final Field serviceCoreField;
    private final Field logoPopupField;
    private final Method calculatorActiveMethod;
    private final int[] candLocation = new int[2];
    private final int[] agentLocation = new int[2];
    private final List<GradientDrawable> slotShapes = new ArrayList<>();

    private Method wrapperViewGetter;
    private Method oemCandViewGetter;
    private Field inputContainerInnerField;
    private Field candidateHandlerField;
    private Field keymapMacField;
    private Field keymapHasToolbarField;
    private Field inputStatMacField;
    private Method inputStatVoiceHwMethod;
    private Method logoRectMethod;
    private Field oemToolbarLayoutField;
    private Field oemToolbarRectsField;
    private Field oemToolbarVisibleField;
    private Method handlerExtraStateMethod;
    private Method handlerPasteMethod;
    private Field oemInputStateField;
    private Method oemInputStateActiveMethod;
    private Method oemHandlerExtra2Method;
    private Method oemHandlerExtra3Method;
    private Field oemCandHasWordsField;
    private Field oemCandStripField;
    private Method oemCandStripActiveMethod;
    private Field kmvmAField;
    private Field kmvmBField;
    private Field kmvmCField;
    private Field kmvmDField;
    private Method kmvmSceneHeightMethod;
    private Field coreCandStateField;
    private Method candStateActiveMethod;
    private Field smartPredictorActiveField;

    private boolean dark;
    private int rowHeight;
    private int leftMarginPx;
    private int rightMarginPx;
    private int leftPad;
    private final int rightPad;
    private final int heightPx;

    static void installHooks(AutofillModule module, ClassLoader loader) {
        try {
            Class<?> candRender = Class.forName("com.baidu.input.ime.render.CandRender", false, loader);
            Class<?> absHandler = Class.forName("com.baidu.input.panel.render.cand.AbsCandHandler", false, loader);
            module.hook(candRender.getDeclaredMethod("m", Canvas.class)).intercept(chain -> {
                savedCanvasDepth.set(-1);
                try {
                    return chain.proceed();
                } finally {
                    int saved = savedCanvasDepth.get();
                    if (saved >= 0 && chain.getArg(0) instanceof Canvas canvas) {
                        canvas.restoreToCount(saved);
                    }
                    savedCanvasDepth.set(-1);
                }
            });
            module.hook(absHandler.getDeclaredMethod("p0", Canvas.class)).intercept(chain -> {
                Object handler = chain.getThisObject();
                int right = clipRightPx;
                if (inlineVisible && right > 0 && handler != null && handler == activeCandHandler
                        && chain.getArg(0) instanceof Canvas canvas && savedCanvasDepth.get() < 0) {
                    savedCanvasDepth.set(canvas.save());
                    canvas.clipRect(0, 0, right, canvas.getHeight());
                }
                return chain.proceed();
            });
            return;
        } catch (ClassNotFoundException ignored) {
            // Fall through to Xiaomi OEM Baidu bindings.
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            AutofillModule.log("Baidu canvas clip hook unavailable: " + unavailable.getClass().getSimpleName());
            return;
        }
        try {
            Class<?> absHandler = Class.forName("hw.i", false, loader);
            module.hook(absHandler.getDeclaredMethod("u", Canvas.class)).intercept(chain -> {
                Object handler = chain.getThisObject();
                int right = clipRightPx;
                if (inlineVisible && right > 0 && handler != null && handler == activeCandHandler
                        && chain.getArg(0) instanceof Canvas canvas) {
                    int save = canvas.save();
                    canvas.clipRect(0, 0, right, canvas.getHeight());
                    try {
                        return chain.proceed();
                    } finally {
                        canvas.restoreToCount(save);
                    }
                }
                return chain.proceed();
            });
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            AutofillModule.log("Baidu OEM canvas clip hook unavailable: " + unavailable.getClass().getSimpleName());
        }
    }

    static BaiduToolbar bind(InputMethodService service, ViewGroup candidate, boolean initialDark) {
        try {
            return new BaiduToolbar(service, candidate, initialDark);
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            AutofillModule.log("Baidu toolbar bindings unavailable: " + unavailable.getClass().getSimpleName());
            return null;
        }
    }

    static boolean isDark(Context context) {
        ClassLoader loader = context.getClassLoader();
        boolean systemDark = (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        try {
            Object[] skinState = querySkinState(loader);
            if (skinState != null) {
                Object settings = skinState[0];
                if (settings != null && findField(settings.getClass(), "a").getBoolean(settings)) {
                    return true;
                }
                Object status = skinState[1];
                boolean oem = Boolean.TRUE.equals(skinState[2]);
                if (status != null) {
                    if (oem) {
                        if (Boolean.TRUE.equals(status.getClass().getMethod("f").invoke(status))) {
                            if (!Boolean.TRUE.equals(status.getClass().getMethod("j").invoke(status))) {
                                return true;
                            }
                            Class<?> config = Class.forName("cw.v", false, loader);
                            if (findField(config, "g0").getBoolean(null)) {
                                return true;
                            }
                            if (Boolean.TRUE.equals(config.getMethod("g").invoke(null))
                                    && Boolean.TRUE.equals(config.getMethod("f").invoke(null))) {
                                return systemDark;
                            }
                            return false;
                        }
                    } else if (Boolean.TRUE.equals(status.getClass().getMethod("g").invoke(status))) {
                        return !Boolean.TRUE.equals(status.getClass().getMethod("j").invoke(status));
                    }
                }
                Class<?> picker = Class.forName("com.baidu.util.ColorPicker", false, loader);
                int fg = (int) picker.getMethod("getUnSelectedColor").invoke(null);
                if (Color.alpha(fg) > 0) {
                    return Color.luminance(fg | 0xff000000) > 0.5f;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Fall back to system configuration.
        }
        return systemDark;
    }

    private static Object[] querySkinState(ClassLoader loader) throws ReflectiveOperationException {
        try {
            Class<?> skinRender = Class.forName("com.baidu.skinrender.SkinRender", false, loader);
            if (skinRender.getMethod("e").invoke(null) != null) {
                return new Object[]{
                        skinRender.getMethod("o").invoke(null),
                        skinRender.getMethod("p").invoke(null),
                        Boolean.FALSE
                };
            }
            return null;
        } catch (ClassNotFoundException ignored) {
            Class<?> oemRender = Class.forName("wk1.b", false, loader);
            if (oemRender.getMethod("x").invoke(null) != null) {
                return new Object[]{
                        oemRender.getMethod("F").invoke(null),
                        oemRender.getMethod("G").invoke(null),
                        Boolean.TRUE
                };
            }
            return null;
        }
    }

    private BaiduToolbar(InputMethodService service, ViewGroup candidate, boolean initialDark)
            throws ReflectiveOperationException {
        super(candidate.getContext());
        this.service = service;
        this.candidate = candidate;
        this.dark = initialDark;
        Class<?> svcClass = service.getClass();
        ClassLoader loader = svcClass.getClassLoader();

        getCandWrapper = svcClass.getMethod("getCandViewWrapper");
        getKeymapViewManager = svcClass.getMethod("getKeymapViewManager");
        getSmartPredictor = svcClass.getMethod("getSmartPredictor");
        isStandardCandOn = svcClass.getMethod("isStandardCandOn");
        isHardKeyboardCandState = svcClass.getMethod("isHardKeyboardCandState");
        isSearchServiceOn = svcClass.getMethod("isSearchServiceOn");
        hasSceneOn = findOptionalMethod(svcClass, "hasSceneOn");

        Method floating;
        boolean oem = false;
        try {
            Class<?> globalClass = Class.forName("com.baidu.input.pub.Global", false, loader);
            floating = globalClass.getMethod("M");
        } catch (ClassNotFoundException ignored) {
            oem = true;
            Class<?> oemGlobal = Class.forName("dj0.l", false, loader);
            floating = oemGlobal.getMethod("e0");
        }
        this.xiaomiOem = oem;
        this.globalIsFloating = floating;
        this.serviceCoreField = oem ? null : findField(svcClass, "u");

        Field popup = null;
        try {
            popup = findField(Class.forName("com.baidu.input.logomenu.LogoGlobal", false, loader), "e");
        } catch (ReflectiveOperationException ignored) {
            // Optional logo popup window guard.
        }
        logoPopupField = popup;

        Method calc = null;
        try {
            calc = Class.forName("com.baidu.input.ime.newcore.operator.CalculatorHandler", false, loader)
                    .getMethod("a");
        } catch (ReflectiveOperationException ignored) {
            // Optional calculator state guard.
        }
        calculatorActiveMethod = calc;

        Object candidateView = resolveCandidateView();
        View candInputView = resolveCandInputView(candidateView);
        Object handler = resolveCandHandler(candidateView);
        rowHeight = (candInputView != null && candInputView.getHeight() > 0) ? candInputView.getHeight() : dp(42);
        Rect logoRect = resolveLogoRect(handler);
        boolean hasLogo = logoRect != null && logoRect.right > 0;
        int logoRight = hasLogo ? logoRect.right : dp(58);
        computeMargins(candInputView, logoRight);
        leftPad = hasLogo ? 0 : dp(12);
        rightPad = dp(16);
        heightPx = Math.min(dp(33), Math.max(dp(26), rowHeight - dp(9)));

        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(leftPad, 0, rightPad, 0);
        setBackgroundColor(Color.TRANSPARENT);
        setClickable(true);
        setVisibility(INVISIBLE);
    }

    @Override
    public LinearLayout bar() {
        return this;
    }

    @Override
    public int cardHeight() {
        return heightPx;
    }

    @Override
    public int availableWidth(boolean hasPinned, int pinnedGapPx) {
        int width = candidate.getWidth() - leftMarginPx - rightMarginPx - leftPad - rightPad;
        if (hasPinned) {
            width -= heightPx + pinnedGapPx;
        }
        return width;
    }

    @Override
    public Drawable cardBackground(boolean pinned, boolean isDark) {
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(heightPx / 2f);
        applySlotStyle(shape, isDark, isDefaultBuiltinSkin());
        slotShapes.add(shape);
        return new RippleDrawable(ColorStateList.valueOf(isDark ? 0x24ffffff : 0x19000000), shape, null);
    }

    @Override
    public View attach(ViewGroup host) {
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, rowHeight, Gravity.TOP);
        params.leftMargin = leftMarginPx;
        params.rightMargin = rightMarginPx;
        host.addView(this, params);
        bringToFront();
        return this;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnPreDrawListener(this);
    }

    @Override
    protected void onDetachedFromWindow() {
        getViewTreeObserver().removeOnPreDrawListener(this);
        clearClipState(resolveCandInputView(resolveCandidateView()));
        super.onDetachedFromWindow();
    }

    @Override
    public boolean onPreDraw() {
        if (candidate.getChildAt(candidate.getChildCount() - 1) != this) {
            bringToFront();
        }
        syncTheme();
        Object candidateView = resolveCandidateView();
        View candInputView = resolveCandInputView(candidateView);
        Object handler = resolveCandHandler(candidateView);
        Rect logoRect = resolveLogoRect(handler);
        boolean hasLogo = logoRect != null && logoRect.right > 0;
        int logoRight = hasLogo ? logoRect.right : dp(58);
        int newLeftPad = hasLogo ? 0 : dp(12);
        if (candInputView != null && candInputView.getHeight() > 0) {
            int prevLeft = leftMarginPx;
            int prevRight = rightMarginPx;
            int newHeight = candInputView.getHeight();
            int relTop = computeMargins(candInputView, logoRight);
            if ((newHeight != rowHeight || leftMarginPx != prevLeft || rightMarginPx != prevRight)
                    && getLayoutParams() instanceof FrameLayout.LayoutParams params) {
                rowHeight = newHeight;
                params.height = newHeight;
                params.leftMargin = leftMarginPx;
                params.rightMargin = rightMarginPx;
                setLayoutParams(params);
            }
            int topPad = getPaddingTop();
            int bottomPad = getPaddingBottom();
            if (logoRect != null && logoRect.height() > 0) {
                int maxShift = Math.max(0, newHeight - heightPx);
                int offset = Math.max(-maxShift, Math.min(maxShift, logoRect.top + logoRect.bottom - newHeight));
                topPad = Math.max(0, offset);
                bottomPad = Math.max(0, -offset);
            }
            if (newLeftPad != leftPad || topPad != getPaddingTop() || bottomPad != getPaddingBottom()) {
                leftPad = newLeftPad;
                setPadding(leftPad, topPad, rightPad, bottomPad);
            }
            setTranslationY(relTop - getTop());
        }
        boolean show = canShowSuggestions(candInputView, candidateView, handler);
        setVisibility(show ? VISIBLE : INVISIBLE);
        boolean clipChanged = (inlineVisible != show) || (show && (activeCandHandler != handler || clipRightPx != logoRight));
        activeCandHandler = show ? handler : null;
        clipRightPx = logoRight;
        inlineVisible = show;
        if (clipChanged && candInputView != null) {
            candInputView.invalidate();
        }
        return true;
    }

    private void clearClipState(View candInputView) {
        boolean wasVisible = inlineVisible;
        inlineVisible = false;
        activeCandHandler = null;
        clipRightPx = 0;
        if (wasVisible && candInputView != null) {
            candInputView.invalidate();
        }
    }

    private void syncTheme() {
        boolean currentDark = isDark(service);
        if (currentDark == dark) {
            return;
        }
        dark = currentDark;
        boolean builtin = isDefaultBuiltinSkin();
        for (GradientDrawable shape : slotShapes) {
            applySlotStyle(shape, currentDark, builtin);
        }
    }

    private boolean canShowSuggestions(View candInputView, Object candidateView, Object handler) {
        if (candInputView == null || candidateView == null || handler == null
                || !candInputView.isShown() || candInputView.getHeight() <= 0) {
            return false;
        }
        try {
            if (!service.isInputViewShown() || service.isFullscreenMode()
                    || !Boolean.TRUE.equals(isStandardCandOn.invoke(service))
                    || Boolean.TRUE.equals(isHardKeyboardCandState.invoke(service))
                    || Boolean.TRUE.equals(globalIsFloating.invoke(null))
                    || Boolean.TRUE.equals(isSearchServiceOn.invoke(service))) {
                return false;
            }
            if (!isMainKeymapActive() || !hasToolbarAndNormalMode(candidateView)
                    || isComposingOrCandidates(candidateView, handler)) {
                return false;
            }
            return !(logoPopupField != null
                    && logoPopupField.get(null) instanceof PopupWindow popup
                    && popup.isShowing());
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            return false;
        }
    }

    private boolean isMainKeymapActive() throws ReflectiveOperationException {
        if (hasSceneOn != null && Boolean.TRUE.equals(hasSceneOn.invoke(service))) {
            return false;
        }
        Object kmvm = getKeymapViewManager.invoke(service);
        if (kmvm == null) {
            return false;
        }
        if (kmvmAField == null) {
            Class<?> kmvmClass = kmvm.getClass();
            kmvmAField = findField(kmvmClass, "a");
            kmvmBField = findField(kmvmClass, "b");
            kmvmCField = findField(kmvmClass, "c");
            kmvmDField = findField(kmvmClass, "d");
            kmvmSceneHeightMethod = kmvmClass.getMethod(xiaomiOem ? "j" : "f");
        }
        Object activeCand = kmvmAField.get(kmvm);
        Object activeSoft = kmvmBField.get(kmvm);
        return activeCand != null && activeCand == kmvmCField.get(kmvm)
                && activeSoft != null && activeSoft == kmvmDField.get(kmvm)
                && ((int) kmvmSceneHeightMethod.invoke(kmvm)) == 0;
    }

    private boolean hasToolbarAndNormalMode(Object candidateView) throws ReflectiveOperationException {
        if (keymapMacField == null) {
            Class<?> cvClass = candidateView.getClass();
            keymapMacField = findField(cvClass, "b");
            keymapHasToolbarField = findField(keymapMacField.getType(), "a");
            inputStatMacField = findField(cvClass, "c");
            inputStatVoiceHwMethod = inputStatMacField.getType().getMethod(xiaomiOem ? "p0" : "m");
        }
        Object keymapMac = keymapMacField.get(candidateView);
        Object statMac = inputStatMacField.get(candidateView);
        return keymapMac != null && keymapHasToolbarField.getBoolean(keymapMac)
                && (statMac == null || !Boolean.TRUE.equals(inputStatVoiceHwMethod.invoke(statMac)));
    }

    private boolean isComposingOrCandidates(Object candidateView, Object handler) throws ReflectiveOperationException {
        if (serviceCoreField != null) {
            Object core = serviceCoreField.get(service);
            if (core != null) {
                if (coreCandStateField == null) {
                    coreCandStateField = findField(core.getClass(), "A");
                    candStateActiveMethod = coreCandStateField.getType().getMethod("o");
                }
                Object candState = coreCandStateField.get(core);
                if (candState != null && Boolean.TRUE.equals(candStateActiveMethod.invoke(candState))) {
                    return true;
                }
            }
        }
        Object predictor = getSmartPredictor.invoke(service);
        if (predictor != null) {
            if (smartPredictorActiveField == null) {
                smartPredictorActiveField = findField(predictor.getClass(), "e");
            }
            if (smartPredictorActiveField.getBoolean(predictor)) {
                return true;
            }
        }
        if (calculatorActiveMethod != null && Boolean.TRUE.equals(calculatorActiveMethod.invoke(null))) {
            return true;
        }
        if (xiaomiOem) {
            if (oemCandHasWordsField == null) {
                Class<?> cvClass = candidateView.getClass();
                oemCandHasWordsField = findField(cvClass, "h");
                oemCandStripField = findField(cvClass, "f");
                oemCandStripActiveMethod = oemCandStripField.getType().getMethod("s");
                oemInputStateField = findField(cvClass, "u");
                oemInputStateActiveMethod = oemInputStateField.getType().getMethod("R");
            }
            Object inputState = oemInputStateField.get(candidateView);
            if (inputState != null && Boolean.TRUE.equals(oemInputStateActiveMethod.invoke(inputState))) {
                return true;
            }
            if (oemCandHasWordsField.getBoolean(candidateView)) {
                Object candStrip = oemCandStripField.get(candidateView);
                if (candStrip != null && Boolean.TRUE.equals(oemCandStripActiveMethod.invoke(candStrip))) {
                    return true;
                }
            }
            if (oemHandlerExtra2Method == null && oemHandlerExtra3Method == null) {
                Class<?> hClass = handler.getClass();
                oemHandlerExtra2Method = findOptionalMethod(hClass, "B1");
                oemHandlerExtra3Method = findOptionalMethod(hClass, "x1");
            }
            return (oemHandlerExtra2Method != null && Boolean.TRUE.equals(oemHandlerExtra2Method.invoke(handler)))
                    || (oemHandlerExtra3Method != null && Boolean.TRUE.equals(oemHandlerExtra3Method.invoke(handler)));
        }
        if (handlerExtraStateMethod == null) {
            Class<?> hClass = handler.getClass();
            handlerExtraStateMethod = hClass.getMethod("E2");
            handlerPasteMethod = hClass.getMethod("x");
        }
        return Boolean.TRUE.equals(handlerExtraStateMethod.invoke(handler))
                || Boolean.TRUE.equals(handlerPasteMethod.invoke(handler));
    }

    private Object resolveCandidateView() {
        try {
            Object wrapper = getCandWrapper.invoke(service);
            if (wrapper == null) {
                return null;
            }
            if (xiaomiOem) {
                if (wrapperViewGetter == null) {
                    wrapperViewGetter = wrapper.getClass().getMethod("n");
                }
                return wrapperViewGetter.invoke(wrapper);
            }
            if (wrapperViewGetter == null) {
                wrapperViewGetter = wrapper.getClass().getMethod("b");
            }
            if (!(wrapperViewGetter.invoke(wrapper) instanceof View candInputView)) {
                return null;
            }
            if (inputContainerInnerField == null) {
                inputContainerInnerField = findField(candInputView.getClass(), "f");
            }
            return inputContainerInnerField.get(candInputView);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    private View resolveCandInputView(Object candidateView) {
        try {
            if (xiaomiOem) {
                if (candidateView == null) {
                    return null;
                }
                if (oemCandViewGetter == null) {
                    oemCandViewGetter = candidateView.getClass().getMethod("getView");
                }
                return oemCandViewGetter.invoke(candidateView) instanceof View v ? v : null;
            }
            Object wrapper = getCandWrapper.invoke(service);
            if (wrapper == null) {
                return null;
            }
            if (wrapperViewGetter == null) {
                wrapperViewGetter = wrapper.getClass().getMethod("b");
            }
            return wrapperViewGetter.invoke(wrapper) instanceof View v ? v : null;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    private Object resolveCandHandler(Object candidateView) {
        if (candidateView == null) {
            return null;
        }
        try {
            if (candidateHandlerField == null) {
                candidateHandlerField = findField(candidateView.getClass(), xiaomiOem ? "H" : "F");
            }
            return candidateHandlerField.get(candidateView);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    private Rect resolveLogoRect(Object handler) {
        if (handler == null) {
            return null;
        }
        try {
            if (xiaomiOem) {
                if (oemToolbarLayoutField == null) {
                    oemToolbarLayoutField = findField(handler.getClass(), "R0");
                    Class<?> layoutClass = oemToolbarLayoutField.getType();
                    oemToolbarRectsField = findField(layoutClass, "q");
                    oemToolbarVisibleField = findField(layoutClass, "t");
                }
                Object layout = oemToolbarLayoutField.get(handler);
                if (layout != null && oemToolbarRectsField.get(layout) instanceof Rect[] rects) {
                    boolean[] visible = oemToolbarVisibleField.get(layout) instanceof boolean[] flags ? flags : null;
                    int maxRight = Math.max(dp(96), candidate.getWidth() / 3);
                    Rect leftmost = null;
                    for (int i = 0; i < rects.length; i++) {
                        Rect r = rects[i];
                        if (r == null || r.left < 0 || r.right <= r.left || r.height() <= 0 || r.right > maxRight) {
                            continue;
                        }
                        if (visible != null && i < visible.length && !visible[i]) {
                            continue;
                        }
                        if (leftmost == null || r.left < leftmost.left) {
                            leftmost = r;
                        }
                    }
                    return leftmost;
                }
                return null;
            }
            if (logoRectMethod == null) {
                logoRectMethod = handler.getClass().getMethod("N");
            }
            if (logoRectMethod.invoke(handler) instanceof Rect rect && rect.right > 0) {
                return rect;
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Use dp fallback.
        }
        return null;
    }

    private int computeMargins(View candInputView, int logoRight) {
        if (candInputView == null || candInputView.getWidth() <= 0) {
            leftMarginPx = logoRight;
            rightMarginPx = 0;
            return 0;
        }
        candInputView.getLocationInWindow(candLocation);
        candidate.getLocationInWindow(agentLocation);
        int relLeft = candLocation[0] - agentLocation[0];
        int relTop = candLocation[1] - agentLocation[1];
        leftMarginPx = Math.max(0, relLeft + logoRight);
        rightMarginPx = Math.max(0, candidate.getWidth() - (relLeft + candInputView.getWidth()));
        return relTop;
    }

    private boolean isDefaultBuiltinSkin() {
        try {
            Object[] skinState = querySkinState(service.getClassLoader());
            if (skinState != null) {
                Object settings = skinState[0];
                if (settings != null && findField(settings.getClass(), "a").getBoolean(settings)) {
                    return false;
                }
                Object status = skinState[1];
                String method = Boolean.TRUE.equals(skinState[2]) ? "f" : "g";
                return status != null && Boolean.TRUE.equals(status.getClass().getMethod(method).invoke(status));
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Treat unknown skin as translucent-friendly.
        }
        return false;
    }

    private static void applySlotStyle(GradientDrawable shape, boolean dark, boolean builtinSkin) {
        if (builtinSkin) {
            shape.setColor(dark ? 0xff383a3f : 0xffffffff);
        } else {
            shape.setColor(dark ? 0x2bffffff : 0xe6ffffff);
        }
        shape.setStroke(0, Color.TRANSPARENT);
    }

    private static Method findOptionalMethod(Class<?> start, String name, Class<?>... parameterTypes) {
        for (Class<?> c = start; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod(name, parameterTypes);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
                // Keep searching superclasses.
            }
        }
        return null;
    }

    private static Field findField(Class<?> start, String name) throws NoSuchFieldException {
        for (Class<?> c = start; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                // Keep searching superclasses.
            }
        }
        throw new NoSuchFieldException(name);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
