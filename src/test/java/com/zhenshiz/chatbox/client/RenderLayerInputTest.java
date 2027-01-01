package com.zhenshiz.chatbox.client;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

class RenderLayerInputTest {
    private final RenderLayerInput<String> input = new RenderLayerInput<>();
    private final Set<Integer> down = new HashSet<>();

    private void key(int key, int action, long time) {
        if (action == GLFW_RELEASE) down.remove(key);
        else down.add(key);
        input.key(key, action, key == GLFW_KEY_LEFT_CONTROL, time, down::contains);
    }

    @Test
    void fastForwardRequiresHalfASecondAndIgnoresKeyRepeat() {
        key(GLFW_KEY_LEFT_CONTROL, GLFW_PRESS, 100);
        key(GLFW_KEY_LEFT_CONTROL, GLFW_REPEAT, 550);
        assertFalse(input.fastForward(599, down::contains));
        assertTrue(input.fastForward(600, down::contains));
        assertTrue(input.fastForward(650, down::contains));
        key(GLFW_KEY_LEFT_CONTROL, GLFW_RELEASE, 660);
        assertFalse(input.fastForward(700, down::contains));
    }

    @Test
    void releasingAnotherKeyCannotRestartFastForward() {
        down.add(GLFW_KEY_W); // Held before the dialog opened.
        key(GLFW_KEY_LEFT_CONTROL, GLFW_PRESS, 0);
        key(GLFW_KEY_W, GLFW_RELEASE, 50);
        key(GLFW_KEY_LEFT_CONTROL, GLFW_REPEAT, 600);
        assertFalse(input.fastForward(700, down::contains));
        key(GLFW_KEY_LEFT_CONTROL, GLFW_RELEASE, 800);
        key(GLFW_KEY_LEFT_CONTROL, GLFW_PRESS, 900);
        assertTrue(input.fastForward(1400, down::contains));
        key(GLFW_KEY_A, GLFW_PRESS, 1500);
        key(GLFW_KEY_A, GLFW_RELEASE, 1510);
        assertFalse(input.fastForward(2100, down::contains));
    }

    @Test
    void checksPhysicalKeysEvenWhenEventsAreMissing() {
        key(GLFW_KEY_LEFT_CONTROL, GLFW_PRESS, 0);
        down.add(GLFW_KEY_LAST);
        assertFalse(input.fastForward(500, down::contains));
        down.remove(GLFW_KEY_LAST);
        assertFalse(input.fastForward(1000, down::contains));
        down.clear();
        input.key(GLFW_KEY_LEFT_CONTROL, GLFW_PRESS, true, 1100, down::contains);
        assertFalse(input.holdingControl());
    }

    private void passUse() {
        input.beginUse();
        input.finishUse();
    }

    @Test
    void releaseBeforeVanillaUseConfirmsExactlyOnce() {
        input.press("line", 0);
        input.release(30);
        passUse();
        assertEquals("line", input.pollClick(50));
        assertNull(input.pollClick(100));
    }

    @Test
    void releaseAfterUseIsJudgedAtReleaseTime() {
        input.press("option", 0);
        passUse();
        assertNull(input.pollClick(50));
        input.release(199);
        assertEquals("option", input.pollClick(210));

        input.press("option", 300);
        passUse();
        input.release(500);
        assertNull(input.pollClick(510));
    }

    @Test
    void longPressAndAutomaticReuseCannotConfirm() {
        input.press("line", 0);
        passUse();
        assertNull(input.pollClick(200));
        input.release(210);
        assertNull(input.pollClick(250));

        input.press("line", 300);
        passUse();
        passUse();
        input.release(400);
        assertNull(input.pollClick(450));
    }

    @Test
    void skippedAndInterruptedUsesAreDiscarded() {
        input.press("unprocessed", 0);
        input.release(10);
        assertNull(input.pollClick(50));
        input.press("early return", 100);
        input.beginUse();
        input.release(110);
        assertNull(input.pollClick(150));
        input.press("busy", 200);
        input.finishUse();
        input.release(210);
        assertNull(input.pollClick(250));
    }

    @Test
    void cancellationCannotBeOverriddenByLaterPass() {
        input.press("line", 0);
        input.beginUse();
        input.cancelClick();
        input.finishUse();
        input.release(20);
        assertNull(input.pollClick(50));
    }

    @Test
    void ambiguousClicksInOneTickAreDiscarded() {
        input.press("first", 0);
        input.release(10);
        input.press("second", 20);
        input.release(30);
        passUse();
        assertNull(input.pollClick(50));
        input.press("next", 60);
        passUse();
        input.release(80);
        assertEquals("next", input.pollClick(100));
    }

    @Test
    void changingLinesKeepsControlButResetClearsBothInputs() {
        key(GLFW_KEY_LEFT_CONTROL, GLFW_PRESS, 0);
        input.press("old", 400);
        passUse();
        input.cancelClick();
        input.release(430);
        assertNull(input.pollClick(450));
        assertTrue(input.fastForward(500, down::contains));
        input.press("new", 510);
        passUse();
        input.reset();
        input.release(520);
        assertNull(input.pollClick(550));
        assertFalse(input.fastForward(550, down::contains));
    }
}
