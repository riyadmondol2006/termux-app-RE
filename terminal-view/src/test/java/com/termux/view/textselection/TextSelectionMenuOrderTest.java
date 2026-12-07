package com.termux.view.textselection;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Android's MenuBuilder takes the top 16 bits of an item's order as its category and throws
 * "order does not contain a valid category" for one that is not a Menu.CATEGORY_* value, which
 * crashed the app on every long press when more used Integer.MAX_VALUE.
 */
public class TextSelectionMenuOrderTest {

    /** Menu.CATEGORY_MASK and Menu.CATEGORY_SHIFT, which are not available in JVM tests. */
    private static final int CATEGORY_MASK = 0xffff0000;
    private static final int CATEGORY_SHIFT = 16;

    private static void assertContainerCategory(String name, int order) {
        assertTrue(name + " must not be negative", order >= 0);
        assertEquals(name + " must be in the container category", 0, (order & CATEGORY_MASK) >>> CATEGORY_SHIFT);
    }

    @Test
    public void ordersHaveAValidCategory() {
        assertContainerCategory("copy", TextSelectionCursorController.ORDER_COPY);
        assertContainerCategory("paste", TextSelectionCursorController.ORDER_PASTE);
        assertContainerCategory("select all", TextSelectionCursorController.ORDER_SELECT_ALL);
        assertContainerCategory("more", TextSelectionCursorController.ORDER_MORE);
        assertContainerCategory("first added action", TextSelectionActionProvider.FIRST_ACTION_ID);
    }

    @Test
    public void addedActionsAreBetweenSelectAllAndMore() {
        assertTrue(TextSelectionCursorController.ORDER_COPY < TextSelectionCursorController.ORDER_PASTE);
        assertTrue(TextSelectionCursorController.ORDER_PASTE < TextSelectionCursorController.ORDER_SELECT_ALL);
        assertTrue(TextSelectionCursorController.ORDER_SELECT_ALL < TextSelectionActionProvider.FIRST_ACTION_ID);
        // Leaves room for many added actions before more.
        assertTrue(TextSelectionActionProvider.FIRST_ACTION_ID + 1000 < TextSelectionCursorController.ORDER_MORE);
    }

}
