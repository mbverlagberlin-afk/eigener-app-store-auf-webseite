package de.onemultimedia.bonblick;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class AngeboteTest {
    private static List<String> suche(String s, String... namen) {
        List<Angebote.Angebot> l = new ArrayList<>();
        for (String n : namen) l.add(Angebote.angebot(n, "", "PENNY", 100, 0, 0));
        List<String> r = new ArrayList<>();
        for (Angebote.Angebot a : Angebote.suche(l, s)) r.add(a.name);
        return r;
    }

    @Test public void ganzeWoerter() {
        assertEquals(List.of("MILPRIMA Faire H-Milch", "Alpenvollmilch"), suche("Milch", "MILPRIMA Faire H-Milch", "Milchreis", "Alpenvollmilch"));
        assertEquals(List.of("Rispentomaten"), suche("Tomaten", "Rispentomaten", "Tomatenmark"));
        assertEquals(List.of("Bananen"), suche("Banane", "Bananen", "Bananenchips"));
        assertEquals(List.of(), suche("Ei", "Reis", "Eisbergsalat"));
        assertEquals(List.of(), suche("", "Reis"));
    }
}
