package de.onemultimedia.holdirapps;

import static org.junit.Assert.*;

import org.junit.Test;

public class VersionTest {
    @Test public void vergleich() {
        assertTrue(Version.neuer("2.10.0", "2.9.9"));
        assertTrue(Version.neuer("v1.3.1", "1.3"));
        assertTrue(Version.neuer("2", "1.9.9"));
        assertFalse(Version.neuer("1.3.0", "1.3"));
        assertFalse(Version.neuer("1.2.9", "1.3.0"));
        assertFalse(Version.neuer("1.0.0-beta", "1.0.0"));
        assertFalse(Version.neuer("", "1.0"));
        assertEquals("2.4.0", Version.ohneV("v2.4.0"));
    }
}
