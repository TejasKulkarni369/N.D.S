package com.example.nds;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

public class AppSearchTest {

    private static List<AppList.Item> apps() {
        return Arrays.asList(
                new AppList.Item("com.snapchat.android", "Snapchat"),
                new AppList.Item("com.android.chrome", "Chrome"),
                new AppList.Item("com.google.android.apps.nbu.paisa.user", "Google Pay"),
                new AppList.Item("com.eg.android.AlipayGphone", "Alipay"),
                new AppList.Item("com.google.android.youtube", "YouTube"),
                new AppList.Item("com.whatsapp", "WhatsApp"),
                new AppList.Item("com.instagram.android", "Instagram"),
                new AppList.Item("com.example.cafe", "Café"),
                new AppList.Item("com.example.ch", "Ch"),
                new AppList.Item("com.google.android.apps.docs", "Google Docs")
        );
    }

    @Test
    public void handlesNullAndEmpty() {
        assertTrue(AppSearch.filter(null, "a").isEmpty());
        assertTrue(AppSearch.filter(Collections.emptyList(), "a").isEmpty());

        List<AppList.Item> src = apps();
        List<AppList.Item> out = AppSearch.filter(src, "   ");
        assertEquals(src.size(), out.size());
        assertNotSame(src, out);
    }

    @Test
    public void ignoresNullItemsAndLabels() {
        List<AppList.Item> src = Arrays.asList(
                null,
                new AppList.Item("com.bad", null),
                new AppList.Item("com.instagram.android", "Instagram")
        );
        List<AppList.Item> out = AppSearch.filter(src, "insta");
        assertEquals(1, out.size());
        assertEquals("Instagram", out.get(0).label);
    }

    @Test
    public void ranksExactThenPrefixThenSubstring() {
        List<AppList.Item> out = AppSearch.filter(apps(), "ch");
        assertEquals(3, out.size());
        assertEquals("Ch", out.get(0).label);
        assertEquals("Chrome", out.get(1).label);
        assertEquals("Snapchat", out.get(2).label);
    }

    @Test
    public void ranksWordStartAheadOfMidWordSubstring() {
        List<AppList.Item> out = AppSearch.filter(apps(), "pay");
        assertEquals(2, out.size());
        assertEquals("Google Pay", out.get(0).label);
        assertEquals("Alipay", out.get(1).label);
    }

    @Test
    public void matchesMultiWordTokensInAnyOrder() {
        List<AppList.Item> out = AppSearch.filter(apps(), "pay google");
        assertEquals(1, out.size());
        assertEquals("Google Pay", out.get(0).label);
    }

    @Test
    public void matchesCamelCaseAndWordInitials() {
        List<AppList.Item> yt = AppSearch.filter(apps(), "yt");
        assertEquals(1, yt.size());
        assertEquals("YouTube", yt.get(0).label);

        List<AppList.Item> wa = AppSearch.filter(apps(), "wa");
        assertEquals(1, wa.size());
        assertEquals("WhatsApp", wa.get(0).label);

        List<AppList.Item> gp = AppSearch.filter(apps(), "gp");
        assertEquals(1, gp.size());
        assertEquals("Google Pay", gp.get(0).label);
    }

    @Test
    public void matchesWithoutAccentsAndUnderTurkishLocale() {
        assertEquals("Café", AppSearch.filter(apps(), "cafe").get(0).label);

        Locale prev = Locale.getDefault();
        try {
            Locale.setDefault(new Locale("tr", "TR"));
            List<AppList.Item> out = AppSearch.filter(apps(), "INSTA");
            assertEquals(1, out.size());
            assertEquals("Instagram", out.get(0).label);
        } finally {
            Locale.setDefault(prev);
        }
    }
}
