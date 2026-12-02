package com.yusufmawj.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ContactLinksTest {
    @Test
    public void nineLinktreePlatforms() {
        assertEquals(9, ContactLinks.ROWS.length);
    }

    @Test
    public void allLinksAreSafeSchemes() {
        for (String[] r : ContactLinks.ROWS) assertTrue(r[0], ContactLinks.isSafe(r[1]));
        assertTrue(ContactLinks.isSafe(ContactLinks.LINKTREE));
    }

    @Test
    public void rejectsUnsafeSchemes() {
        assertFalse(ContactLinks.isSafe("javascript:alert(1)"));
        assertFalse(ContactLinks.isSafe("http://example.com"));
        assertFalse(ContactLinks.isSafe("file:///etc/passwd"));
        assertFalse(ContactLinks.isSafe(null));
    }

    @Test
    public void everyRowHasIconPathAndColor() {
        for (String[] r : ContactLinks.ROWS) {
            assertTrue(r[0], r[2].startsWith("#"));
            assertTrue(r[0], r[3].length() > 50);
        }
    }
}
