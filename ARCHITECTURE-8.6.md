# 8.6 Réglages du launcher : architecture (à lire, jamais à coller)

**Constat (2026-11-29)** : 8.6 est déjà codé et poussé (commit `190cc62`, 25/11). Il reste à **vérifier sur le Pixel**, puis à finir les **icônes** (seul point de 8.6 encore ouvert dans `docs/todo.md`). Le flou reste hors étape.

## Fichiers et rôles
| Fichier | Rôle | Analogie Python |
|---|---|---|
| `data/LauncherSettings.kt` | `LauncherSettings` (data class : cases claires, coins, texte, ombre, icônes, contraste, teinte) + `SettingsStore` (lit/écrit en JSON dans le DataStore) | `@dataclass` + `json.dumps` dans un fichier, avec un générateur qui renvoie la nouvelle valeur à chaque écriture |
| `MainActivity.kt` | collecte le flux des réglages et le donne à `LauncherTheme` ; `onSettingsChange` = sauvegarde | la boucle principale qui recharge la config |
| `ui/LauncherColors.kt` | `LauncherTheme` : calcule la palette (clair/sombre, contraste, teinte) et l'échelle de police, les publie en `CompositionLocal` | un `contextvars.ContextVar` : tout le code « en dessous » lit la config sans la recevoir en paramètre |
| `ui/LauncherStyle.kt` | constantes du design + listes de choix (`cornerChoices`, `fontScaleChoices`, `tintChoices`) ; `cornerRadius` lu dans les réglages | module `settings.py` |
| `ui/SettingsScreen.kt` | l'écran : une `SettingRow` par réglage, pastilles, appui = `edit(s.copy(...))` | un formulaire où chaque clic fait `save(replace(s, champ=val))` |
| `ui/Tile.kt` | `Modifier.tileShadow` : ombre décalée sous chaque case | décorateur appliqué à chaque case |
| `ui/AppLauncher.kt` + `data/AppsSource.kt` | lit `settings.icons` ; `AppsSource` choisit la silhouette (mono → couche avant → icône entière, seuil `SOLID_RATIO`) | |

## Flux d'un réglage
```
pastille touchée → edit(s.copy(coins=14)) → SettingsStore.save (DataStore)
  → flux settings émet → MainActivity → LauncherTheme(settings) → tout se redessine
```
Ouverture : bouton « réglages » de la barre d'édition, ou **appui long sur la barre des espaces** (`HomeScreen.settingsOpen`).

## Pièges
- **Jamais renommer un champ** de `LauncherSettings` : l'ancienne sauvegarde JSON serait ignorée (retour aux défauts). On ajoute, avec une valeur par défaut. Idem pour un `enum` : ajouter en fin.
- L'échelle de texte **multiplie** celle du téléphone (Paramètres › Affichage › Taille de police) : 125 % + police système grande = énorme.
- La palette est recalculée seulement quand `lightTiles`, `contrast` ou `tint` changent (`remember`) : normal, pas un bug.
