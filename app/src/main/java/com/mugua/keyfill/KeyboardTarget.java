package com.mugua.keyfill;

import android.content.ComponentName;

import androidx.annotation.StringRes;

enum KeyboardTarget {
    WETYPE(Family.WETYPE, "com.tencent.wetype", ".plugin.hld.WxHldService", ":hld",
            "com.tencent.wetype.plugin.hld.candidate.ImeCandidateView", R.string.ime_wechat),
    XIAO_AI(Family.XIAO_AI, "com.xiaomi.type", "com.mi.ime.MiInputMethodService", "",
            "mb.u0", R.string.ime_xiaoai),
    SOGOU(Family.SOGOU, "com.sohu.inputmethod.sogou", ".SogouIME", "",
            "com.sohu.inputmethod.main.view.IMEInputCandidateViewContainer", R.string.ime_sogou),
    SOGOU_XIAOMI(Family.SOGOU, "com.sohu.inputmethod.sogou.xiaomi", ".SogouIME", "",
            "com.sohu.inputmethod.main.view.IMEInputCandidateViewContainer", R.string.ime_sogou_xiaomi),
    BAIDU(Family.BAIDU, "com.baidu.input", ".ImeService", "",
            "com.baidu.input.ime.keymap.CandFrameAgent", R.string.ime_baidu),
    BAIDU_XIAOMI(Family.BAIDU, "com.baidu.input_mi", ".ImeService", "",
            "e00.e", R.string.ime_baidu_xiaomi),
    IFLYTEK(Family.IFLYTEK, "com.iflytek.inputmethod", ".FlyIME", "",
            "com.iflytek.inputmethod.keyboard.normal.InputView", R.string.ime_iflytek),
    IFLYTEK_XIAOMI(Family.IFLYTEK, "com.iflytek.inputmethod.miui", ".FlyIME", "",
            "com.iflytek.inputmethod.keyboard.normal.InputView", R.string.ime_iflytek_xiaomi),
    DOUBAO(Family.DOUBAO, "com.bytedance.android.doubaoime", ".ImeService", "",
            "com.bytedance.common_biz.tool_bar.view.views.CandidateToolbarHostLayout", R.string.ime_doubao);

    enum Family {
        WETYPE,
        XIAO_AI,
        SOGOU,
        BAIDU,
        IFLYTEK,
        DOUBAO
    }

    final Family family;
    final String packageName;
    final String serviceId;
    final String processName;
    final String containerClass;
    @StringRes
    final int labelRes;

    KeyboardTarget(Family family, String packageName, String serviceName, String processSuffix,
            String containerClass, @StringRes int labelRes) {
        this.family = family;
        this.packageName = packageName;
        serviceId = ComponentName.createRelative(packageName, serviceName).flattenToShortString();
        processName = packageName + processSuffix;
        this.containerClass = containerClass;
        this.labelRes = labelRes;
    }
}
