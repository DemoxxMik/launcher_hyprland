# 7b Flou + grain : prompt unique (à coller dans une NOUVELLE conversation Android Studio)

Copier tout le bloc ci-dessous.

```
Projet : launcher Android Compose (com.example.launcher_hyprland, minSdk 33). Étape 7b : effets visuels discrets.
Avant de modifier, lis librement tout le code utile de app/src/main (en particulier Tile.kt, HomeScreen.kt,
AppLauncher.kt, LauncherColors.kt, LauncherStyle.kt, data/LauncherSettings.kt, SettingsScreen.kt,
data/ThemeSettings.kt, MainActivity.kt, PaletteWidget.kt) pour bien t'intégrer. Respecte docs/todo.md
(n'y fais rien sans demande). Style : calme, pastel, AUCUN néon, lueur, particule ni animation continue.
Rien ne doit se redessiner en boucle (batterie) : tout est statique, recalculé seulement quand la taille,
la position d'une case, le fond d'écran ou un réglage change.

1. Source du fond d'écran (data/WallpaperSource.kt)
   - Fournit en StateFlow une ImageBitmap du fond d'écran système RÉDUITE (~1/6 de l'écran) et déjà floutée
     une fois (en arrière-plan, Dispatchers.Default), ou null si indisponible.
   - Ordre : (a) WallpaperManager.getDrawable() dans un try/catch (SecurityException probable sur Android 14+
     sans permission spéciale : ne demande AUCUNE permission) ; (b) sinon une copie gardée dans filesDir
     quand le fond est choisi via le widget thème (ThemeSettings.setWallpaper) : enregistre aussi
     WallpaperManager.getWallpaperId(FLAG_SYSTEM) et ignore la copie si l'id a changé ; (c) sinon null.
     Fond animé (live wallpaper) = null.
   - Se met à jour via OnColorsChangedListener (déjà utilisé dans MainActivity).
   - Calcul de cadrage identique au système : image mise à l'échelle « center crop » sur la taille
     de l'écran (fenêtre entière, barres système comprises), sans défilement.

2. Flou derrière les cases (verre dépoli discret)
   - Dans Tile : si effets actifs et bitmap dispo, dessiner derrière le fond de case la portion du fond
     d'écran flouté correspondant à la position de la case dans la fenêtre (onGloballyPositioned /
     positionInWindow), découpée à la forme de la case. Puis le fond de case par-dessus avec une opacité
     réduite (constante LauncherStyle.tileAlphaBlur ≈ 0.80, au lieu de 0.90) : on devine le fond flou.
   - Le texte reste net. Les espaces entre cases restent nets (fond système).
   - Sans bitmap : rendu actuel inchangé.

3. Flou fort derrière le lanceur (AppLauncher, façon rofi)
   - Le panneau couvre tout l'accueil. Fond du panneau = fond d'écran flouté (rayon plus fort,
     constante LauncherStyle.launcherBlur) + fond de case à ~0.70 : on ne lit plus les cases dessous.
   - En plus, l'accueil derrière reçoit Modifier.blur (API 31+) quand le lanceur est ouvert.
   - Si pas de bitmap : utiliser window.attributes.blurBehindRadius + FLAG_BLUR_BEHIND pendant
     l'ouverture (vérifier windowManager.isCrossWindowBlurEnabled, désactivé en économie de batterie),
     sinon simple voile sombre. Remettre à zéro à la fermeture.
   - Flou progressif : pendant le balayage vers le haut, le rayon du flou de l'accueil et l'opacité
     du panneau suivent la progression du doigt (0 → 1), puis finissent en animation courte.
     Aucun calcul quand le doigt ne bouge pas.

4. Grain de film fixe (AGSL)
   - ui/GrainShader.kt : un RuntimeShader AGSL, bruit par hachage des coordonnées en pixels (pas de
     temps, pas d'uniform animé), uniforms : intensité, taille du grain, décalage (position de la case
     dans la fenêtre pour que le grain soit continu d'une case à l'autre).
   - Dessiné via ShaderBrush par-dessus le fond de case, SOUS le contenu, alpha très faible
     (LauncherStyle.grainAmount ≈ 0.05). Aussi sur le panneau du lanceur.
   - Un seul RuntimeShader partagé (remember au niveau du thème), pas un par recomposition.

5. Réglages (data/LauncherSettings.kt + SettingsScreen.kt)
   - Ajouter à la FIN de LauncherSettings, avec valeur par défaut (ne renomme rien) :
     effects: Boolean = true, blur: Int = 1 (0 aucun, 1 doux, 2 fort), grain: Int = 1 (0 aucun, 1 léger, 2 moyen).
   - Trois SettingRow : « effets » (oui/non, coupe tout), « flou » et « grain » (masqués ou grisés si effets = non).
   - Transmettre aux composables via le CompositionLocal de LauncherTheme, comme shadow.

6. Autres effets AGSL (un RuntimeShader partagé par effet, chacun coupé si effects = false)
   a. Dégradé Material You : très doux (accent1/accent3/neutral de LauncherColors, alpha faible) sous
      le fond de case, en coordonnées fenêtre (continu entre cases). FIXE : redessiné seulement quand
      la palette ou la disposition change.
   b. Case active : réfraction légère du fond flouté sur le bord intérieur (quelques dp, décalage de
      l'échantillonnage de la texture floue) + contour fin conservé. Pas de halo extérieur.
   c. Transition entre espaces : dissolution par seuil sur un bruit AGSL, pilotée par la fraction de
      défilement du pager (pas par le temps). Rien au repos.
   d. Ondulation au toucher d'une case : onde depuis le point touché, ~400 ms, une seule fois
      (Animatable 0→1 puis arrêt), amplitude très faible.
   e. Réglages : ajouter en fin de LauncherSettings gradient, refraction, transition, ripple
      (Boolean = true), une SettingRow chacun, grisées si effects = false.
   Si un effet est trop lourd, dis-le plutôt que de le dégrader en silence.

À la fin : vérifie que le projet compile (corrige jusqu'à ce que ce soit le cas). Puis donne :
- la liste des fichiers créés et modifiés (en signalant les NOUVEAUX à ajouter à Git) ;
- en 5 lignes max, comment ça s'emboîte, avec une analogie Python ou GLSL ;
- un test par effet sur le Pixel 9a (quoi regarder, et comment voir si on est en repli sans bitmap).
```

## Si ça bloque
- Rien de flou : le Pixel refuse sans doute la lecture du fond (cas b ou c). Re-choisir le fond via le widget thème pour créer la copie.
- Si la conversation AS s'enlise : nouvelle conversation, coller seulement le point qui pose problème + le message d'erreur.
