# Tous les widgets d'un coup (prompt à coller dans UNE nouvelle conversation Android Studio)

Fait l'étape 6b (widgets tiers) ; musique, météo et Claude passent par 6b. Modèle conseillé : Opus (gros chantier).

---
Contexte : launcher Compose (Kotlin, minSdk 33, targetSdk 37). Avant de coder, lis librement tout le projet (`app/src/main` entier, `docs/`, `ROADMAP.md`), surtout les points d'intégration d'un widget : `model/TileNode.kt` (`WidgetType`), `ui/widgets/WidgetContent.kt` (`when`, `label()`, `widgetClickable`), `ui/WidgetPicker.kt` (`pickerOrder`), `ThemeWidget.kt` et `BatteryWidget.kt` (modèles), `data/*Source.kt`, `AppsSource.kt`, `AndroidManifest.xml`. Lis aussi `launcher/etape-5/ARCHITECTURE-5e-sommeil.md` si présent.

Objectif : développer en une passe (A) l'étape 6b, l'hébergement de widgets Android tiers dans les cases, puis (B) deux widgets maison (favoris, musique) et une extension des notes. Le widget sommeil est DÉJÀ FAIT : ne le recrée pas, ne le modifie pas. Ne touche pas au tiling hors besoin.

A. WidgetType.HOSTED « widget android » (6b) : une case peut afficher n'importe quel widget d'une autre app, via `AppWidgetHost` / `AppWidgetManager` / `AppWidgetHostView`. Sert pour : **météo native du Pixel** (couplée à l'heure si le widget météo de Google l'offre ; sinon garde l'horloge maison à côté, dans une case voisine), **Claude** (s'il propose un widget ; sinon un raccourci maison qui ouvre l'appli, sur une conversation éphémère uniquement si un lien profond ou une action le permet : ne devine rien, dis ce que tu as obtenu).
 - Choix du widget : liste des `AppWidgetProviderInfo` installés (nom + aperçu), puis `bindAppWidgetIdIfAllowed` / intent `ACTION_APPWIDGET_BIND` pour l'autorisation système, puis `ACTION_APPWIDGET_CONFIGURE` si le widget a une activité de configuration.
 - Le `appWidgetId` est stocké **dans la feuille de l'arbre** (ajoute un champ optionnel à `Leaf`, valeur par défaut, compatible avec la sauvegarde JSON existante) ; libère l'id (`deleteAppWidgetId`) quand la case est fermée ou change de widget. Le `AppWidgetHost` démarre/arrête l'écoute selon le cycle de vie (`startListening` seulement quand l'accueil est visible).
 - Taille : transmets la taille de la case au widget (`updateAppWidgetSize`) et à chaque redimensionnement. Coins arrondis et fond comme les autres cases (clip).
 - Conflits de toucher : le widget hébergé capte ses propres touchers ; garde le 1er toucher = sélection de la case et l'appui long = mode édition, comme pour les autres widgets.
 - Si aucun widget Spotify / météo / Claude n'est installé dans la liste, dis-le clairement dans la réponse.

B. Deux widgets maison (valeurs ajoutées **en fin** de `WidgetType`, ne renomme rien ; chacun = `data/XxxSource` + `ui/widgets/XxxWidget` + libellé + `pickerOrder` + `WidgetContent`) :
1. FAVORITES « favoris » : la case est un petit bouton/en-tête (« favoris · N apps ») ; un toucher ouvre une fenêtre (overlay) avec la liste des apps favorites (toucher = lancer), un mode « modifier » pour **ajouter** (choix parmi `AppsSource`) ou **supprimer** une app, et un moyen de la refermer (retour ou toucher en dehors). Liste ordonnée, sauvegardée (DataStore).

2. NOTES + tâches (PAS de nouveau `WidgetType`) : étends le widget et l'éditeur de notes existants (`NotesWidget`, `NoteEditor`, `NotesStore`) pour gérer des cases à cocher. Une ligne commençant par `- [ ] ` ou `- [x] ` est une tâche : dans la case, toucher la case à cocher la coche/décoche (zone cliquable seulement si `interactive`) ; dans l'éditeur, un bouton « tâche » insère `- [ ] `. Le texte reste du texte brut dans le même stockage : aucune migration, les anciennes notes s'affichent comme avant. Tâches cochées atténuées/barrées. Bouton « + » visible dans la case elle-même (case active, hors édition) : il ajoute directement une ligne `- [ ] ` en fin de note et ouvre l'éditeur plein écran avec le curseur dessus, sans passer par le menu.

3. MUSIC « musique » (Spotify) : widget maison au style du launcher (MonoText, couleurs du thème) : titre, artiste, précédent / lecture-pause / suivant, via `MediaSessionManager.getActiveSessions` filtré sur `com.spotify.music` (constante facile à élargir) + `NotificationListenerService` (accès spécial : bouton qui ouvre `ACTION_NOTIFICATION_LISTENER_SETTINGS`, message clair sans). Pochette en petit si disponible (`MediaMetadata`), sinon rien. Rien en lecture : « rien en lecture », toucher = ouvrir Spotify.

Vérifie à la fin que CHAQUE widget apparaît dans le sélecteur.

Règles : couleurs uniquement via `LauncherTheme.colors`, tailles via `LauncherStyle`, texte via `MonoText` (auto-ajusté quand utile), `collectAsStateWithLifecycle` pour tout Flow (rien ne tourne quand l'accueil est caché), zones cliquables seulement si `interactive` avec appui long renvoyé à la case. Ne touche pas au tiling ni aux réglages hors besoin. Si une décision est ambiguë, choisis le plus simple et note-la.

À la fin : vérifie que ça compile, liste les fichiers touchés, **liste ceux à ajouter à Git (Unversioned Files)**, les permissions/réglages à accorder à la main sur le Pixel (admin, autorisations de widgets), et un test de 1 ligne par widget.
---

Pour toi après coup (grand test) : widget musique Spotify ; widget météo du Pixel ; widget/raccourci Claude ; favoris ; redimensionner et fermer une case avec un widget hébergé ; redémarrer le téléphone. Plantage : Paramètres › Applis › Applis par défaut › Appli d'écran d'accueil › Pixel Launcher. Avant `adb uninstall` : « retirer l'admin ».
