package de.onemultimedia.bonblick;

import android.app.Activity;
import android.net.Uri;
import android.os.Bundle;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

/** Nur in der Testfassung: schreibt zu jedem Foto im Ordner „ein“ die erkannten Wörter und Zeilen in eine Datei. */
public final class Mitschreiber extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        File ordner = getExternalFilesDir("ein");
        new Thread(() -> {
            File[] l = ordner.listFiles((d, n) -> n.endsWith(".jpg"));
            if (l != null) for (File f : l) {
                Ocr.mitschrift = new StringBuilder();
                try {
                    List<String> z = Ocr.lies(getApplicationContext(), Uri.fromFile(f));
                    for (String s : z) Ocr.mitschrift.append("Z\t").append(s).append('\n');
                } catch (Exception e) { Ocr.mitschrift.append("F\t").append(e).append('\n'); }
                schreibe(new File(ordner, f.getName() + ".txt"), Ocr.mitschrift.toString());
            }
            schreibe(new File(ordner, "fertig"), "ja");
        }).start();
    }

    private static void schreibe(File f, String s) { try { Files.write(f.toPath(), s.getBytes(StandardCharsets.UTF_8)); } catch (Exception e) { android.util.Log.e("Bonblick", "" + e); } }
}
