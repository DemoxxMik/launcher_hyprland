# 5e1 Minuteur de sommeil (prompt à coller dans une NOUVELLE conversation Android Studio)

---
Contexte : launcher Compose (Kotlin, minSdk 33, targetSdk 37). Explore librement tout le code utile avant de modifier, en particulier les points d'intégration d'un widget : `model/TileNode.kt` (`WidgetType`), `ui/widgets/WidgetContent.kt` (`when`, `label()`, `widgetClickable`), `ui/WidgetPicker.kt` (`pickerOrder`), `ui/widgets/ThemeWidget.kt` (modèle d'un widget interactif), `data/BatterySource.kt`, `AndroidManifest.xml`.

Objectif : widget « sommeil » qui verrouille le téléphone après une durée choisie.
1. `WidgetType.SLEEP` ajouté **en fin** d'enum (ne renomme rien), libellé « sommeil », présent dans le sélecteur et dans `WidgetContent`.
2. Admin d'appareil : `data/SleepAdminReceiver.kt` (DeviceAdminReceiver vide) + `res/xml/sleep_admin.xml` avec uniquement `<force-lock/>`, déclaré dans le manifeste (permission `BIND_DEVICE_ADMIN`).
3. `data/SleepTimer.kt` (sans Compose) : `start(minutes)` enregistre l'heure de fin (DataStore ou SharedPreferences) et programme `AlarmManager.setExactAndAllowWhileIdle` vers `SleepLockReceiver` ; `cancel()` ; `remaining(): Flow` (tick 1 s, null si aucun minuteur ou heure passée) ; `isAdminActive()`. Permission `USE_EXACT_ALARM`. PendingIntent `FLAG_IMMUTABLE`, le même pour programmer et annuler.
4. `data/SleepLockReceiver.kt` (exported=false) : envoie la touche média PAUSE via `AudioManager.dispatchMediaKeyEvent`, puis `DevicePolicyManager.lockNow()` si l'admin est actif, puis efface l'heure de fin.
5. `ui/widgets/SleepWidget.kt` : étiquette `TileLabel("sommeil")`. Sans admin : « autoriser » ouvre `ACTION_ADD_DEVICE_ADMIN` (avec une phrase d'explication) ; revérifie au retour. Sinon, à l'arrêt : pastilles 15 30 45 60 (+ « 1 » pour tester) ; en cours : temps restant mm:ss en grand (auto-ajusté) + « annuler ». Zones cliquables seulement si `interactive`, appui long renvoyé à la case.

Règles : couleurs via `LauncherTheme.colors`, tailles via `LauncherStyle`, `collectAsStateWithLifecycle` pour le Flow. Ne touche pas au tiling. Vérifie que ça compile, liste les fichiers touchés (dont ceux à ajouter à Git), et explique en 5 lignes avec une analogie Python pourquoi c'est l'alarme et non le widget qui compte le temps.
---

Fini quand : avec « 1 », une vidéo YouTube se met en pause puis l'écran se verrouille ; « annuler » empêche le verrouillage.
