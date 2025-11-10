# AquaEngine

Moteur de rendu Kotlin/JVM basé sur LWJGL 3 et Vulkan.

Ce dépôt contient l'ossature d'un moteur de rendu temps réel (Vulkan) écrit en Kotlin, construit avec Gradle, et livré avec des exemples de shaders, des utilitaires de compilation des shaders ainsi que des outils de qualité (ktlint, detekt, kover, dokka).

## Sommaire
- Prérequis
- Installation et démarrage rapide
- Compilation et exécution
- Shaders (GLSL → SPIR-V)
- Structure du projet
- Tâches Gradle utiles
- Qualité, tests et couverture
- Génération de la documentation
- Dépannage (Vulkan / GPU)

## Prérequis
- JDK 21 (ou supérieur compatible). Le projet configure `jvmToolchain(21)`.
- Gradle Wrapper (inclus dans le dépôt : `gradlew`, `gradlew.bat`). Aucune installation de Gradle requise.
- Pilotes GPU à jour avec support Vulkan.
- (Optionnel, mais recommandé) Vulkan SDK pour disposer de `glslc` (compilateur GLSL → SPIR‑V) si vous souhaitez recompiler les shaders.

## Installation et démarrage rapide
Cloner le dépôt puis, à la racine du projet :

Windows :
```
./gradlew.bat run
```

Linux / macOS :
```
./gradlew run
```

La classe principale est configurée via `application { mainClass.set("fr.wolfdev.aquaengine.MainKt") }` (déduite de `group` et `project.name`).

## Compilation et exécution
- Construire sans exécuter :
  - Windows : `./gradlew.bat build`
  - Linux/macOS : `./gradlew build`
- Exécuter l'application :
  - Windows : `./gradlew.bat run`
  - Linux/macOS : `./gradlew run`

Les natives LWJGL sont résolues automatiquement selon l'OS (Windows, Linux, macOS).

## Shaders (GLSL → SPIR‑V)
Les shaders d'exemple se trouvent dans `src/main/resources/shaders` :
- `triangle.vert` et `triangle.frag`
- Les binaires compilés `.spv` correspondants sont versionnés pour faciliter l'exécution immédiate.

Des scripts de compilation sont fournis :
- Windows : `src/main/resources/compile.bat`
- Linux/macOS : `src/main/resources/compile.sh`

Pré-requis : avoir `glslc` dans le PATH (installé avec le Vulkan SDK).

Exemple (Windows) :
```
cd src\main\resources
compile.bat
```
Exemple (Linux/macOS) :
```
cd src/main/resources
bash compile.sh
```

Astuce : si vous modifiez les shaders GLSL, recompilez pour régénérer les `.spv`.

## Structure du projet
```
AquaEngine
├─ build.gradle.kts
├─ settings.gradle.kts
├─ gradle/ (wrapper, versions)
├─ src/
│  └─ main/
│     ├─ kotlin/fr/wolfdev/aquaengine/...
│     └─ resources/
│        ├─ shaders/ (GLSL + SPIR‑V)
│        ├─ textures/
│        └─ compile.(bat|sh)
└─ README.md
```

Points notables côté code :
- Rendu Vulkan avec LWJGL (`render/*`, `render/image/*`, `render/buffer/*`).
- Gestion des pipelines (`render/GraphicsPipeline.kt`) et des layouts (`render/DescriptorSetLayoutBindings.kt`).
- Utilitaires Vulkan (allocation mémoire, debug, types, etc.).

## Tâches Gradle utiles
- Lancer l'app : `gradlew run`
- Construire : `gradlew build`
- Nettoyer : `gradlew clean`
- Mettre à jour les dépendances (version catalogs) : gérer via `gradle/libs.versions.toml`

## Qualité, tests et couverture
Le projet inclut plusieurs outils :
- ktlint : `gradlew ktlintCheck` (et formatage auto : `gradlew ktlintFormat`)
- detekt : `gradlew detekt` (config : `config/detekt/detekt.yml` si présent)
- Tests (JUnit) : `gradlew test`
- Couverture (Kover) : `gradlew koverHtmlReport` ou `gradlew koverXmlReport`

Des dossiers de sortie et rapports sont ignorés par Git via `.gitignore`.

## Génération de la documentation
Dokka est configuré via le plugin Gradle.
- Générer la doc HTML : `gradlew dokkaHtml`
- La sortie se trouve typiquement sous `build/dokka`.

## Dépannage (Vulkan / GPU)
- Assurez-vous que votre GPU et vos pilotes supportent Vulkan.
- Sous Windows, installer le Vulkan SDK peut aider (fournit les Validation Layers et `glslc`).
- Si l'application plante au démarrage, vérifiez les messages des Validation Layers (si activées) et que les extensions requises par votre plateforme (surface, swapchain) sont disponibles.
- En cas de crash lié aux shaders, recompilez les GLSL en `.spv` et assurez-vous que les chemins de ressources sont corrects.

## Licence
Ajoutez ici la licence de votre choix (MIT/Apache-2.0/BSD-3-Clause, etc.).
