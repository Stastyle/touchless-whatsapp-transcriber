package com.touchless.studio.whatsapptranscriberb79459;

import android.content.Context;

/** Settings for the Google speech engine (shares only). Off by default; runs before Gemini, then ivrit.ai. */
public final class GoogleSpeechSettings {
 private static final String PREFS="google_speech";
 private GoogleSpeechSettings(){}
 public static boolean enabled(Context c){return GoogleSpeechTranscriber.supported()&&c.getSharedPreferences(PREFS,0).getBoolean("enabled",false);}
 public static void enable(Context c,boolean yes){c.getSharedPreferences(PREFS,0).edit().putBoolean("enabled",yes).apply();}
 /** When Google fails, continue with the next engine: Gemini if it is on, then the local ivrit.ai model. */
 public static boolean fallback(Context c){return c.getSharedPreferences(PREFS,0).getBoolean("fallback",true);}
 public static void setFallback(Context c,boolean yes){c.getSharedPreferences(PREFS,0).edit().putBoolean("fallback",yes).apply();}
 public static final String CHAIN="סדר הנפילה: Google ← Gemini (אם הוא מופעל ויש מפתח API) ← ivrit.ai המקומי.";
 public static final String PRIVACY="ההקלטה נשלחת לשרתים של Google לתמלול. לעברית אין חבילה אופליין, ולכן אין במנוע הזה תמלול מקומי. התמלול מגיע בלי פיסוק, ולפעמים נבלעות מילים בסוף ההודעה.";
}
