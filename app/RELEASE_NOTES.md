# Release notes

## v1.02.04
- Google and Gemini can now be on together and form a chain for shared voice notes: Google first, then Gemini (only when it is on and has an API key, with its own model order), then the local ivrit.ai model. Before, turning one on turned the other off, and a failed Google attempt went straight to ivrit.ai.
- The progress text and the result screen name the engine that is actually running, plus the reason for every switch (for example "Google: …" then "Gemini: …").
- Google ו-Gemini יכולים לפעול יחד כשרשרת לשיתוף הודעות קוליות: קודם Google, אחריו Gemini (רק אם הוא מופעל ויש מפתח API, לפי סדר המודלים שלו), ובסוף ivrit.ai המקומי. עד עכשיו הפעלת אחד כיבתה את השני, וכשל של Google עבר ישר ל-ivrit.ai.
- טקסט ההתקדמות ומסך התוצאה מציגים את המנוע שרץ בפועל ואת הסיבה לכל מעבר.

## v1.02.03
- While a failed Google or Gemini attempt falls back to the local ivrit.ai model, the progress text now names ivrit.ai instead of the engine that failed.
- כשמנוע Google או Gemini נכשל וממשיכים עם ivrit.ai המקומי, טקסט ההתקדמות מציג עכשיו את ivrit.ai ולא את המנוע שנכשל.

## v1.02.02
- New optional engine for shared voice notes: Google speech recognition (the recognizer behind Gboard), no API key. The note is fed to Android's SpeechRecognizer as a file at 8x real time, long notes come back in segments, and a microphone foreground service keeps it running when you return to WhatsApp. Android 13+.
- Off by default. Turning it on shows a privacy notice and asks for the microphone permission (the recognizer requires it even for files). Gemini and the local ivrit.ai model are unchanged; Google and Gemini are mutually exclusive.
- Clear Hebrew messages for missing permission, no network, no speech and unsupported language; one automatic retry on network errors; optional fallback to the local ivrit.ai model.
- מנוע חדש ואופציונלי לשיתוף הודעות קוליות: זיהוי הדיבור של Google (המנוע שמאחורי Gboard), בלי מפתח API. ההודעה מוזנת כקובץ בקצב פי 8 מהזמן האמיתי, הודעות ארוכות מתומללות במקטעים, ושירות חזית מסוג מיקרופון שומר על התמלול כשחוזרים ל-WhatsApp. דורש Android 13 ומעלה.
- כבוי כברירת מחדל. ההפעלה מציגה אזהרת פרטיות ומבקשת הרשאת מיקרופון (המנוע דורש אותה גם לקובץ). ההקלטה נשלחת לשרתים של Google, כי אין חבילת עברית אופליין. אין פיסוק, ולפעמים נבלעות מילים בסוף ההודעה.
- הודעות שגיאה ברורות בעברית, ניסיון חוזר אחד בשגיאת רשת, ונפילה אופציונלית ל-ivrit.ai המקומי. Gemini ו-ivrit.ai לא השתנו.

## v1.01.01
- Gemini Live Transcribe WebSocket transport with PCM audio, verbatim transcription, language detection and selected-model fallback.
- Live model selection and project-specific quota guards; no automatic change to existing priorities.
