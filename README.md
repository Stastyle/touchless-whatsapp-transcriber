# Whatsapp Transcriber

אפליקציית אנדרואיד שהופכת הודעות קוליות מ-WhatsApp לטקסט. משתפים את ההודעה הקולית עם האפליקציה ומקבלים תמלול שאפשר להעתיק. כברירת מחדל התמלול רץ על המכשיר, עם מודל Whisper שכוונן לעברית, וההקלטה לא נשלחת לשום מקום.

An Android app that turns WhatsApp voice notes into text. Share a voice note to the app
and get a transcript you can copy. By default transcription runs on the device, with a
Whisper model fine-tuned for Hebrew, and the recording is not sent anywhere. Optional
cloud transcription through Google Gemini is available with your own API key. The
interface is mostly in Hebrew.

This is an independent project. It is not affiliated with WhatsApp or Meta.

## הורדה

מורידים את ה-APK מה-[Release האחרון](https://github.com/Stastyle/touchless-whatsapp-transcriber/releases/latest) ופותחים אותו בטלפון. אנדרואיד יבקש פעם אחת אישור להתקנה מהמקור הזה. נדרש אנדרואיד 8.0 ומעלה.

בהפעלה הראשונה מתקינים את מודל העברית מתוך האפליקציה. זו הורדה חד-פעמית של כ-875MB, שדורשת לפחות 1.1GB של מקום פנוי.

## איך משתמשים

### שיתוף הודעה קולית (הדרך הפשוטה)

1. ב-WhatsApp: לחיצה ארוכה על הודעה קולית, ואז ⋮ ו-Share.
2. בוחרים "תמלול הודעה קולית" מתוך רשימת השיתוף.
3. התמלול מופיע בחלון אחד, עם כפתור להעתקה וכפתור חזרה ל-WhatsApp.

בדרך הזו לא נדרשת הרשאה ללכידת מסך.

### בועה צפה (תמלול בזמן ניגון)

1. מפעילים את הבועה הצפה מתוך האפליקציה. בשלב הזה שום לכידה לא מתחילה.
2. ב-WhatsApp מקישים על הבועה ומאשרים לאנדרואיד את הלכידה לאותה הפעלה.
3. מנגנים את ההודעה. מקישים שוב על הבועה כדי לעצור ולשחרר את הלכידה.

בזמן שהלכידה פעילה עוצמת המדיה מורדת לאפס, והיא מוחזרת בסיום. הדרך הזו תלויה במה שאנדרואיד ו-WhatsApp מאפשרים ללכוד, ולפעמים מתקבל שקט במקום שמע. במקרה כזה משתמשים בשיתוף.

## מנועי תמלול

| מנוע | איפה רץ | מה צריך |
|---|---|---|
| [ivrit.ai](https://huggingface.co/ivrit-ai) Whisper Large v3 Turbo (Q8) | על המכשיר | הורדה חד-פעמית של המודל. ההורדה מאומתת ב-SHA-256 |
| Google Gemini (אופציונלי) | בענן של Google | מפתח API משלך |

כמה דברים על מסלול Gemini:

- הוא כבוי עד שמדביקים מפתח API ומפעילים אותו. המפתח נשמר מוצפן במכשיר.
- בוחרים אילו מודלים לנסות ובאיזה סדר, ואפשר להגדיר לכל מודל מגבלות קצב (RPM, TPM, RPD) כדי לא לחרוג מהמכסה.
- אם מודל מחזיר שגיאת מכסה או לא זמין, האפליקציה עוברת למודל הבא ברשימה, ובסוף למודל המקומי.

## פרטיות

- **תמלול מקומי:** ההקלטה והתמלול נשארים במכשיר.
- **Gemini:** כשהמסלול מופעל, קובץ השמע נשלח ל-Google. בתוכנית החינמית Google עשויה להשתמש בנתונים בהתאם לתנאים שלה.
- מעבר לכך, האפליקציה מתחברת לרשת רק כדי להוריד את המודל מ-Hugging Face.

## מגבלות

- התמלול המקומי כבד למעבד ולזיכרון, ולוקח יותר זמן ממסלול הענן.
- הודעות ארוכות מאוד עלולות לחרוג מהגודל שאפשר לשלוח ל-Gemini. במקרה כזה משתמשים במודל המקומי.

## הרשאות

| הרשאה | למה |
|---|---|
| אינטרנט, מצב רשת | הורדת המודל, ומסלול Gemini אם הופעל |
| הקלטת שמע, שירות חזית, שינוי הגדרות שמע | לכידת השמע במצב הבועה הצפה |
| הצגה מעל אפליקציות אחרות | הבועה הצפה |
| התראות, רטט | סטטוס התמלול |

## בנייה

| | |
|---|---|
| Package | `com.touchless.studio.whatsapptranscriberb79459` |
| שפה / ממשק | Java, רכיבי View של אנדרואיד |
| תלויות | `dev.ffmpegkit-maintained:whisper-android`, Kotlin stdlib ו-coroutines |

- **במחשב:** פותחים את התיקייה ב-Android Studio (קובצי ה-Gradle נמצאים כאן), או מריצים `gradle :app:assembleDebug`.
- **בטלפון:** פותחים את הפרויקט ב-Touchless Studio ולוחצים Build.

בנייה מהריפו נחתמת במפתח שונה מזה של ה-APK שב-Release, ולכן אנדרואיד לא יתקין אותה מעל האפליקציה המותקנת. צריך להסיר קודם את הגרסה הקיימת.

[HANDOFF.md](HANDOFF.md) מתאר איך האפליקציה בנויה. `studio.json` הוא תיאור הפרויקט של Touchless Studio.

## קרדיטים

- מודל העברית: [ivrit.ai](https://huggingface.co/ivrit-ai), בגרסת GGML מכווצת של [Tagidu](https://huggingface.co/tagidu/ivrit-whisper-large-v3-turbo-ggml-quantized).
- נבנה עם Touchless Studio.
