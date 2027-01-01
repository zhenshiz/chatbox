package com.zhenshiz.chatbox.client;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

class RenderLayerInputTest {
    private final RenderLayerInput<String> input = new RenderLayerInput<>();
    private final Set<Integer> held = new HashSet<>();

    private void key(int key, int action, long time) {
        if (action == GLFW_RELEASE) held.remove(key);
        else held.add(key);
        input.key(key, action, key == GLFW_KEY_LEFT_CONTROL || key == GLFW_KEY_RIGHT_CONTROL, time, held::contains);
    }

    @Test
    void onlyFreshSoloControlCanStartFastForward() {
        for (int control : new int[]{GLFW_KEY_LEFT_CONTROL, GLFW_KEY_RIGHT_CONTROL}) {
            key(control, GLFW_PRESS, 100);
            key(control, GLFW_REPEAT, 500);
            assertFalse(input.fastForward(599, held::contains));
            assertTrue(input.fastForward(600, held::contains));
            assertTrue(input.fastForward(1100, held::contains));
            key(control, GLFW_RELEASE, 1101);
            assertFalse(input.fastForward(1101, held::contains));
        }
    }

    @Test
    void sprintInEitherOrderDisarmsControlUntilRepressed() {
        key(GLFW_KEY_W, GLFW_PRESS, 0);
        key(GLFW_KEY_LEFT_CONTROL, GLFW_PRESS, 10);
        key(GLFW_KEY_W, GLFW_RELEASE, 20);
        key(GLFW_KEY_LEFT_CONTROL, GLFW_REPEAT, 700);
        assertFalse(input.fastForward(1300, held::contains));
        key(GLFW_KEY_LEFT_CONTROL, GLFW_RELEASE, 1400);
        key(GLFW_KEY_LEFT_CONTROL, GLFW_PRESS, 1500);
        key(GLFW_KEY_W, GLFW_PRESS, 1510);
        key(GLFW_KEY_W, GLFW_RELEASE, 1520);
        assertFalse(input.fastForward(2100, held::contains));
        key(GLFW_KEY_LEFT_CONTROL, GLFW_RELEASE, 2110);
        key(GLFW_KEY_LEFT_CONTROL, GLFW_PRESS, 2120);
        assertTrue(input.fastForward(2620, held::contains));
    }

    @Test
    void evenUnboundKeysAndMissedEventsInterruptFastForward() {
        held.add(GLFW_KEY_F25);
        key(GLFW_KEY_LEFT_CONTROL, GLFW_PRESS, 0);
        held.remove(GLFW_KEY_F25);
        assertFalse(input.fastForward(500, held::contains));
        key(GLFW_KEY_LEFT_CONTROL, GLFW_RELEASE, 600);
        key(GLFW_KEY_LEFT_CONTROL, GLFW_PRESS, 700);
        assertTrue(input.fastForward(1200, held::contains));
        held.add(GLFW_KEY_LAST);
        assertFalse(input.fastForward(1201, held::contains));
        held.remove(GLFW_KEY_LAST);
        assertFalse(input.fastForward(1300, held::contains));
    }

    @Test
    void releasingControlOrHittingAnotherKeyImmediatelyStopsFastForward() {
        key(GLFW_KEY_RIGHT_CONTROL, GLFW_PRESS, 0);
        assertTrue(input.fastForward(500, held::contains));
        key(GLFW_KEY_LEFT_SHIFT, GLFW_PRESS, 510);
        key(GLFW_KEY_LEFT_SHIFT, GLFW_RELEASE, 511);
        assertFalse(input.fastForward(1200, held::contains));
        key(GLFW_KEY_RIGHT_CONTROL, GLFW_RELEASE, 1300);
        key(GLFW_KEY_RIGHT_CONTROL, GLFW_PRESS, 1310);
        key(GLFW_KEY_RIGHT_CONTROL, GLFW_RELEASE, 1809);
        assertFalse(input.fastForward(1810, held::contains));
    }

    @Test
    void resetsDoNotRearmHeldKeysOrForwardReleasesToNewDialogue() {
        key(GLFW_KEY_LEFT_CONTROL, GLFW_PRESS, 0);
        input.press("old", 500);
        pass();
        input.reset();
        key(GLFW_KEY_LEFT_CONTROL, GLFW_REPEAT, 600);
        input.release(610);
        assertNull(input.pollClick(620));
        assertFalse(input.fastForward(1200, held::contains));
    }

    private void pass() {
        input.beginUse();
        input.finishUse();
    }

    @Test
    void shortReleaseBeforeUseWaitsForGameAndIsDeliveredOnce() {
        input.press("option", 100);
        input.release(145);
        pass();
        // 客户端卡顿不会把已经松开的短按误算成长按。
        assertEquals("option", input.pollClick(600));
        assertNull(input.pollClick(601));
    }

    @Test
    void shortReleaseAfterUseDoesNotConfirmOnPress() {
        input.press("line", 100);
        pass();
        assertNull(input.pollClick(120));
        assertNull(input.pollClick(220));
        input.release(299);
        assertEquals("line", input.pollClick(320));
        assertNull(input.pollClick(330));
    }

    @Test
    void longPressOrGameRepeatNeverConfirmsEvenIfEveryAttemptPasses() {
        input.press("long", 0);
        pass();
        input.release(200);
        assertNull(input.pollClick(201));
        input.press("repeat", 300);
        pass();
        pass();
        input.release(480);
        assertNull(input.pollClick(490));
        input.press("held", 500);
        pass();
        assertNull(input.pollClick(700));
        pass();
        input.release(1100);
        assertNull(input.pollClick(1200));
    }

    @Test
    void failureCancellationOrEarlyReturnCannotBeOverwrittenByLaterPass() {
        input.press("fail", 0);
        input.beginUse();
        input.cancelClick();
        input.finishUse();
        input.release(60);
        assertNull(input.pollClick(70));
        input.press("canceled", 100);
        input.beginUse();
        input.release(160);
        assertNull(input.pollClick(170));
        input.press("busy", 200);
        input.finishUse();
        input.release(260);
        assertNull(input.pollClick(270));
        input.press("ignored", 300);
        input.release(360);
        assertNull(input.pollClick(370));
        pass();
        assertNull(input.pollClick(380));
    }

    @Test
    void repeatedUseThatBypassesBothHandsAlsoDiscardsTheFirstPass() {
        input.press("line", 0);
        pass();
        assertNull(input.pollClick(50));
        input.finishUse();
        input.release(170);
        assertNull(input.pollClick(200));
    }

    @Test
    void changedLineOrOverlappingClicksCannotConfirmTheWrongTarget() {
        input.press("old", 0);
        pass();
        input.cancelClick();
        input.release(20);
        assertNull(input.pollClick(25));
        input.press("first", 30);
        input.release(40);
        input.press("second", 50);
        input.release(60);
        pass();
        pass();
        assertNull(input.pollClick(70));
        input.press("fresh", 80);
        pass();
        input.release(90);
        assertEquals("fresh", input.pollClick(95));
    }
}
