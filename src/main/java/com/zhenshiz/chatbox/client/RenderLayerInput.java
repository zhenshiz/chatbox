package com.zhenshiz.chatbox.client;

import org.lwjgl.glfw.GLFW;

import java.util.function.IntPredicate;

/** 渲染层的 Ctrl 快进和右键点按。时间均为单调时钟的毫秒数，T 是按下右键时的目标。 */
final class RenderLayerInput<T> {
    private static final int FAST_FORWARD_MS = 500;
    private static final int LONG_PRESS_MS = 200;

    private int controlKey = GLFW.GLFW_KEY_UNKNOWN;
    private long controlStart;

    // 只在新的按下事件中开始计时。组合键松开、键盘自动重复都不能重新开始计时。
    void key(int key, int action, boolean control, long now, IntPredicate isDown) {
        if (action == GLFW.GLFW_REPEAT) return;
        stopFastForward();
        if (action == GLFW.GLFW_PRESS && control && onlyKeyDown(key, isDown)) {
            controlKey = key;
            controlStart = now;
        }
    }

    private static boolean onlyKeyDown(int pressed, IntPredicate isDown) {
        if (!isDown.test(pressed)) return false;
        // 包括未绑定游戏操作的键，也能检测对话出现之前就按住的键。
        for (int key = GLFW.GLFW_KEY_SPACE; key <= GLFW.GLFW_KEY_LAST; key++) {
            if (key != pressed && isDown.test(key)) return false;
        }
        return true;
    }

    boolean holdingControl() {
        return controlKey != GLFW.GLFW_KEY_UNKNOWN;
    }

    boolean fastForward(long now, IntPredicate isDown) {
        if (!holdingControl() || now - controlStart < FAST_FORWARD_MS) return false;
        if (onlyKeyDown(controlKey, isDown)) return true;
        stopFastForward();
        return false;
    }

    void stopFastForward() {
        controlKey = GLFW.GLFW_KEY_UNKNOWN;
    }

    private enum Use { IDLE, PRESSED, CHECKING, PASSED, CANCELED }

    private Use use = Use.IDLE;
    private T target;
    private long pressedAt;
    private boolean released;

    void press(T target, long now) {
        // 同一 tick 积压多次点击时无法安全对应各次使用结果，放弃本次确认。
        if (use != Use.IDLE) {
            cancelClick();
            return;
        }
        this.target = target;
        pressedAt = now;
        released = false;
        use = Use.PRESSED;
    }

    void release(long now) {
        if (use == Use.IDLE || use == Use.CANCELED) return;
        if (now - pressedAt >= LONG_PRESS_MS) cancelClick();
        else released = true;
    }

    void beginUse() {
        if (use == Use.PRESSED) use = Use.CHECKING;
        else cancelClick(); // 按住右键触发原版连续使用
    }

    void finishUse() {
        if (use == Use.CHECKING) use = Use.PASSED;
        else cancelClick(); // 未进入双手循环的使用也不能沿用前一次 PASS
    }

    void cancelClick() {
        if (use == Use.IDLE) return;
        use = Use.CANCELED;
        target = null;
    }

    // 松开可能早于当 tick 的物品使用。等原版处理完输入后再取出，未处理或提前返回均作废。
    T pollClick(long now) {
        if (use == Use.IDLE) return null;
        if (use == Use.PASSED && !released && now - pressedAt < LONG_PRESS_MS) return null;
        T click = use == Use.PASSED && released ? target : null;
        use = Use.IDLE;
        target = null;
        return click;
    }

    void reset() {
        stopFastForward();
        use = Use.IDLE;
        target = null;
    }
}
