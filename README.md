<div align="center">

<img src="assets/logo.png" alt="SkyHand" width="140">

# SHCompagnons

*Compagnons en entités d'affichage envoyées par paquets, déplacés et animés par le client.*

<img src="https://img.shields.io/badge/Paper-26.3-f2a900?style=for-the-badge" alt="Paper 26.3"> <img src="https://img.shields.io/badge/Java-25-e76f00?style=for-the-badge" alt="Java 25"> <img src="https://img.shields.io/badge/SkyHand-Opale%20%C2%B7%20Lobby-3aa655?style=for-the-badge" alt="SkyHand Opale · Lobby">

</div>

---

## Présentation

Compagnons en entités d'affichage envoyées par paquets, déplacés et animés par le client.

Un compagnon accompagne son propriétaire : une tête de joueur (avec ou sans textures successives) ou n'importe quel modèle importé de [block-display.com](https://block-display.com/browse) / BDEngine.

Utilisé sur : **Opale · Lobby**.

## Fonctionnement

Le modèle n'existe que chez les joueurs (entités `item_display`, `block_display`, `text_display` envoyées en paquets, aucune entité côté serveur) :

- **ATTACHED** (par défaut) : la première pièce du modèle est passagère du joueur, les autres sont passagères d'elle. Le client déplace le compagnon avec le joueur à chaque image, sans paquet de position, même en courant, en élytre ou sur une monture.
- **FREE** : le compagnon flotte et rattrape le joueur avec un temps de retard ; une position est envoyée toutes les quelques ticks et le client lisse le trajet.

Le serveur n'envoie ensuite que l'orientation quand le joueur tourne la tête (lissée par le client), les images clés des animations (le client fait le trajet entre deux images) et les changements de texture.

Un modèle peut animer ses propres pièces (ailes qui battent, oreilles, bras qui salue, yeux qui clignent) en plus du mouvement d'ensemble du compagnon : voir [Animer les pièces d'un modèle](#animer-les-pièces-dun-modèle). Le jar fournit 58 modèles animés, tous faits pour SkyHand. Les joueurs qui voient un compagnon sont exactement ceux qui voient son propriétaire (événements de suivi de Paper), plus le propriétaire lui-même : aucun parcours des joueurs à chaque tick.

Le compagnon suit la **taille** de son propriétaire (attribut `scale` : potion, élixir géant ou minuscule) : décalage et taille du modèle sont multipliés par elle, relue 4 fois par seconde, et un changement est lissé sur 4 ticks (`companion_settings.follow_owner_scale`).

Un propriétaire **invisible** (potion, effet `give-effects` de WorldGuard, autre plugin) n'est plus vu de personne, et son compagnon non plus : il disparaît de chez les autres joueurs et revient avec le propriétaire. Le propriétaire garde le sien, comme son propre corps translucide (`companion_settings.show_to_owner_when_invisible`). L'invisibilité est lue à chaque tick, un test de drapeau par compagnon. Un propriétaire en vanish que les autres ne peuvent plus suivre n'a déjà plus de compagnon chez eux.

**Accroupi**, le propriétaire fige l'orientation de son compagnon : il peut se retourner pour le regarder. Au relevé, le compagnon reprend son regard en `turn.resume_smoothing_ticks` ticks (`turn.freeze_when_sneaking: false` pour qu'il suive toujours le regard).

Les listes de passagers envoyées par le serveur ou par UnlimitedNametags gardent le compagnon (écouteur `SET_PASSENGERS` en priorité basse, seul paquet écouté).

Le compagnon choisi est enregistré en base (table `player_pets`) et relu à chaque connexion : un joueur le garde d'un serveur à l'autre dès que les serveurs partagent la même base. Avec **SHNetwork** (facultatif), `/shcompagnons set` et `/shcompagnons unset` atteignent aussi un joueur connecté sur un autre serveur du réseau. Sans SHNetwork, ou avec `reseau.actif: false`, seuls les joueurs du serveur sont atteints.

## Importer un modèle de block-display.com

N'importe quel modèle de [block-display.com](https://block-display.com/browse) devient un compagnon, sans pack de ressources ni mod côté joueur.

### 1. Récupérer la commande

1. Ouvrir la page du modèle et attendre que l'aperçu 3D soit chargé.
2. Cliquer **Get the command**. La fenêtre **Export to Minecraft** s'ouvre.
3. Garder les réglages par défaut :

   | Réglage | Valeur |
   |---|---|
   | Export type | **Model only** |
   | Command version | **Minecraft 26.3** |
   | Command format | **Command Block** (pas Axiom) |

4. Cliquer **Copy** sur la ligne **Summon #1**. Un gros modèle a plusieurs lignes (**Summon #2**, **Summon #3**…) : les copier toutes.

Les lignes **Remove Block_Display** / **Remove Item_Display** (`/kill`) ne servent pas.

### 2. Déposer le fichier

Coller la commande dans `plugins/SHCompagnons/models/<nom>.txt`, une commande par ligne, dans l'ordre. Le nom du fichier (sans `.txt`, en minuscules) est le nom du modèle.

```text
# Sunken Mossy Smooth Stone, par NightSteak9 : https://bde.gg/b/22159
/summon block_display ~-0.5 ~-0.5 ~-0.5 {Passengers:[{id:"minecraft:item_display",item:{id:"minecraft:player_head",...}}]}
```

Les lignes qui commencent par `#` sont des commentaires. Une ligne `/kill` collée par erreur est ignorée.

### 3. Vérifier le modèle

`/shcompagnons reload` puis `/shcompagnons models` :

```text
« SH » 1 modèle(s) importé(s) :
• pierre : 8 entités, 1.00 x 1.00 x 1.00 blocs
```

La taille affichée est la taille d'origine. Si le modèle n'apparaît pas, la console dit pourquoi (`aucune commande /summon trouvée`, `illisible : …`).

### 4. Déclarer le compagnon

Dans `config.yml`, section `pets` :

```yaml
pets:
  pierre:
    displayname: "&2Pierre moussue"
    model: pierre
    animation: GLIDE
    placement:
      scale: 0.4
```

Taille en jeu = taille d'origine × `placement.scale`. Pour comparer, une tête de compagnon fait 0,25 bloc (0,5 × 0,5). Un modèle de 2 blocs de haut à `scale: 0.2` fait 0,4 bloc.

### 5. Essayer, régler, donner

1. `/shcompagnons reload` puis `/shcompagnons preview pierre` : le compagnon s'affiche sur soi pendant 30 s, visible de soi seul (F5 pour le voir), sans rien enregistrer.
2. Ajuster `placement` (`scale`, `offset`, `rotation`), puis `/shcompagnons reload` et `/shcompagnons preview pierre` à nouveau.
3. `/shcompagnons set <joueur> pierre` pour le donner.

### Bon à savoir

- **Placement** : le modèle est recentré tout seul ; `placement.offset` désigne la position de son centre, dans le repère du joueur décrit en tête de `config.yml`. Le déplacer dans l'aperçu du site ne change rien. Le tourner avant **Get the command** change bien la commande.
- **Animations** : celles de BDEngine ne sont pas reprises. Seule la pose du modèle compte ; le mouvement du compagnon vient de `animation` (`FLOAT`, `GLIDE`, `BOUNCING`, `SPIN`…) et, pour ses pièces, des poses du fichier de modèle ([Animer les pièces d'un modèle](#animer-les-pièces-dun-modèle)).
- **Modèles refusés** : un modèle dont une entité s'étend sur plus de 64 blocs. Certains modèles du site étirent une tête sur des milliers de blocs pour n'en montrer qu'une face (plans transparents) ; ils ne peuvent pas servir de compagnon.
- **Coût** : chaque entité du modèle est envoyée à chaque joueur qui voit le compagnon, puis chacune reçoit un paquet quand le propriétaire tourne la tête et à chaque image clé de l'animation. Un modèle de 10 entités coûte donc 10 fois une tête seule, en permanence. Limite : `companion_settings.max_model_parts` (12 par défaut), au-delà le compagnon est refusé au chargement. Viser 8 ou moins.
- **Préchargement** : un client télécharge la texture d'une tête la première fois qu'il l'affiche et montre une tête par défaut en attendant. Le compagnon apparaît donc d'abord réduit à un point pendant `companion_settings.preload_ticks` (12), le temps de télécharger ses textures et celles que ses animations afficheront, puis se déploie.
- **Repos** : quand le propriétaire n'a ni bougé ni tourné la tête depuis `companion_settings.rest_after_seconds` (30), son compagnon revient à sa position neutre et arrête son animation ; il repart au premier mouvement. Un joueur absent ne coûte alors plus aucun paquet.
- **Sens** : le modèle doit regarder vers +z, l'avant du joueur. Beaucoup de modèles du site regardent vers -z ou -x : corriger avec `placement.rotation.y` (180 ou 90).
- **Modèles fournis** : ceux du jar (dossier `models/`) sont copiés dans `plugins/SHCompagnons/models/` quand ils y manquent, jamais remplacés. Pour reprendre un modèle fourni après une mise à jour, supprimer son fichier.
- **Licence** : elle figure sur la page du modèle. En **BDL BY-NC** (usage non commercial), demander à l'auteur avant de vendre le compagnon en boutique.
- **Autres sources** : les commandes de BDEngine (bdengine.app, **Export to Minecraft**) se collent de la même façon. Un fichier `.yml` de BlockDisplayCreator (`display.spawn-command`) se dépose tel quel dans `models/`. Un `.mcfunction` avec des lignes `summon` se dépose aussi.
- **Formats lus** :
  - transformations en 16 nombres ou en translation/rotations/échelle
  - passagers imbriqués et plusieurs commandes par modèle
  - objets à composants (1.20.5+) et anciennes têtes `SkullOwner`
  - blocs avec propriétés
  - textes JSON ou SNBT

## Animer les pièces d'un modèle

Après sa pose de base, un fichier de modèle peut décrire des animations : le même modèle dans d'autres poses, à des instants donnés d'un cycle qui se répète. Seules les entités qui bougent ou changent de texture d'une pose à l'autre sont animées ; le client fait le trajet d'une pose à la suivante.

```text
/summon block_display ~ ~ ~ {Passengers:[...]}
@animation loop=40
@pose 10
/summon block_display ~ ~ ~ {Passengers:[...]}
@pose 30
/summon block_display ~ ~ ~ {Passengers:[...]}
@animation loop=120
@pose 114
/summon block_display ~ ~ ~ {Passengers:[...]}
```

| Ligne | Rôle |
|---|---|
| première commande `/summon` | Pose de base : instant 0 de chaque cycle, pose du compagnon au repos. |
| `@animation loop=<ticks>` | Ouvre une animation qui se répète tous les `<ticks>` ticks. |
| `@pose <tick>` | Le modèle entier à cet instant du cycle : mêmes entités, dans le même ordre que la pose de base. |

- À la fin du cycle, le modèle revient à la pose de base.
- Plusieurs animations tournent chacune à leur rythme. Une entité peut bouger dans l'une et changer de texture (ou de bloc) dans une autre.
- Depuis BDEngine : exporter le même projet dans chaque pose, sans ajouter ni retirer d'élément entre deux exports.
- Ces animations s'ajoutent à `animation` du compagnon (`BOUNCING`, `GLIDE`…) : une pièce ne reçoit qu'une cible à la fois, calculée avec les deux. Elles s'arrêtent comme elle au repos.
- Un modèle qui fait déjà son saut dans ses poses (les slimes fournis) se déclare avec `animation: NONE`.
- **Coût** : un paquet par entité animée à chacune de ses poses, pour chaque joueur qui voit le compagnon. Une entité qui ne change pas dans une animation ne coûte rien, et une pose qu'une entité traverse déjà en allant de la précédente à la suivante n'est pas envoyée. `/shcompagnons models` donne le nombre d'entités animées de chaque modèle.
- Une transformation écrite en `translation`, `left_rotation`, `scale`, `right_rotation` s'anime mieux qu'une transformation en 16 nombres : le client anime ces quatre valeurs séparément.

### États

Un modèle peut aussi décrire des états : des cycles complets où chaque pièce suit ses propres images clés. C'est le format des modèles fournis.

```text
/summon block_display ~ ~ ~ {Passengers:[...]}
@state idle length=120
@track 0 0:<10 nombres> 11:<10 nombres> 40:<10 nombres>
@track 3 0:<10 nombres> 60:<10 nombres>
@state walk length=20
@track 0 0:<10 nombres> 10:<10 nombres>
```

| Ligne | Rôle |
|---|---|
| première commande `/summon` | Pose de base : celle d'une pièce sans piste dans l'état joué. |
| `@state <nom> length=<ticks>` | Ouvre un état qui dure `<ticks>` ticks. |
| `@track <pièce> <tick>:<10 nombres> ...` | Images clés d'une pièce de l'état (numéro de la pièce dans le modèle, à partir de 0) : le tick (le premier à 0, croissant, avant la fin de l'état), puis la translation (3 nombres), la rotation gauche en quaternion x, y, z, w (4 nombres) et l'échelle (3 nombres). |

- `idle` est joué au repos, `walk` tant que le compagnon avance, `interact` quand le propriétaire clique sur son compagnon. Un modèle sans `walk` garde `idle` en avançant.
- Un état change en douceur : chaque pièce rejoint en quelques ticks la pose que le nouvel état lui donne.

### Modèles fournis

Le jar contient 58 modèles, tous faits pour SkyHand dans Blockbench et décrits avec les trois états `idle`, `walk` et `interact` : `abeille`, `alex`, `amongus`, `axolotl`, `bebe_yoda`, `bonhomme_de_neige`, `boulon`, `cadeau`, `capybara`, `carton`, `champignon`, `cochon`, `cookie`, `dragon_end`, `dragon_guimauve`, `elephant`, `ete_crabe`, `ete_flamant`, `ghast`, `ghast_joyeux`, `golem_cuivre`, `grimoire`, `halloween_araignee`, `halloween_fantome`, `herisson`, `jeb`, `kappa`, `lapin`, `manchot`, `maneki`, `meduse`, `noel_pain_epices`, `noel_phoque`, `noel_renne`, `nouille`, `nounours`, `obsidienne`, `ornithorynque`, `panda`, `panda_roux`, `paques_canard`, `paques_lapin_chocolat`, `perroquet`, `piquant`, `poulet`, `r2d2`, `sculk`, `secret_chaudiere`, `shiba`, `slime`, `slime_bleu`, `slime_choco`, `slime_dore`, `steve`, `teckel`, `tortue`, `villageois`, `zombie`. Le projet de chacun (`.bbmodel`) est dans [`atelier/blockbench/`](atelier/blockbench/).

L'[atelier](atelier/README.md) fabrique ces modèles, les rend en image tels que le plugin les lit et chiffre leur coût réseau.

## Clic sur son compagnon

Un joueur qui vise son compagnon et clique le fait sauter (un saut puis un petit rebond, vus de tous ceux qui voient le compagnon), avec une particule au-dessus de lui. Le joueur entend le son du compagnon et lit une phrase tirée au hasard dans `click_phrases` de `messages.yml`, au-dessus de sa barre d'objets ou dans le chat.

- Le compagnon n'a pas de hitbox (entités d'affichage) : le clic compte quand le regard du joueur passe sur le modèle, à portée de main. Rien n'est ajouté chez les clients et aucun paquet ne part tant que personne ne clique.
- Clic gauche toujours. Clic droit seulement avec un objet en main ou un bloc visé : sans cela le client n'envoie rien au serveur.
- Accroupi, le compagnon ne tourne plus avec le regard : le joueur peut se tourner vers lui pour le viser. Dès qu'il le regarde, le compagnon se tourne vers lui et lui fait face (`turn.face_owner_when_watched`), puis reprend sa place quand le joueur regarde ailleurs ou se relève.
- Réglages dans `companion_settings.click` (délai entre deux réactions, hauteur du saut, marge de visée, son par défaut, particule, affichage de la phrase) ; chaque compagnon peut avoir son son (`click.sound`, `click.pitch`).
- Coût d'un saut : 6 images clés par entité du modèle et par joueur qui voit le compagnon, au plus une fois par `cooldown_ticks`.

## Aperçu privé

`/shcompagnons preview` montre un compagnon à un seul joueur, sans rien enregistrer : pour régler un modèle sur soi, ou pour qu'un joueur essaie un compagnon avant de l'acheter.

- Le joueur est seul à voir l'aperçu. Les autres voient toujours son vrai compagnon ; lui ne le voit plus jusqu'à la fin de l'aperçu.
- Rien ne change en base ni dans le compagnon équipé : `%shcompagnons_current_pet_type%`, la carte « équipé » des menus et le bonus d'exp de network donnent toujours le vrai compagnon.
- `current` montre le compagnon équipé du joueur, et suit un changement de compagnon pendant l'aperçu. Sans compagnon équipé, l'aperçu n'en montre aucun, et le vrai reste caché au joueur de la même façon.
- **Porteur** : le joueur lui-même, ou l'entité dont l'UUID est donné (une entité chargée de son monde, par exemple un mannequin à son image qu'il est seul à voir). Elle porte alors le compagnon chez ce joueur seulement : le compagnon suit son orientation (son lacet sur le serveur, lu à chaque tick), sa taille et ses déplacements (état `walk`, animations) comme ceux d'un joueur, à la même place par rapport au sommet de sa hitbox. Il monte sur elle dès que le client du joueur la voit, et les listes de passagers que le serveur lui envoie pour elle le gardent.
- **Fin** : à la fin de la durée (`companion_settings.preview` : 30 s par défaut, 600 au plus), avec `preview stop`, quand le porteur disparaît ou change de monde, quand le joueur change de monde ou se déconnecte, à son aperçu suivant et à `/shcompagnons reload`. Le joueur retrouve alors son compagnon.
- **Réaction** : `/shcompagnons react <joueur>` fait réagir le compagnon que le joueur voit comme le sien (celui de son aperçu s'il en regarde un), comme au clic de son propriétaire mais sans viser : saut ou animation `interact` pour ceux qui le voient, son, particule et phrase, même délai entre deux réactions. Un aperçu porté par une autre entité ne se vise pas, seul `react` le fait réagir. Lancée depuis la console, elle ne répond rien (sauf joueur absent).
- **Forme de la commande** : avec au moins deux arguments, un premier argument qui est le pseudo d'un joueur en ligne désigne ce joueur ; sinon c'est le compagnon à essayer sur soi. Seule exception, pour un joueur qui tape la commande : un pseudo qui est aussi un compagnon, suivi d'une durée (`preview <pseudo> 20`), reste l'essai sur soi. `stop` et `current` sont réservés. L'entité peut suivre directement le compagnon, sans durée.
- **Coût** : celui d'un compagnon porté, envoyé à un seul joueur ; pendant ce temps, son vrai compagnon ne lui est plus envoyé. Mesuré sur un Capybara (11 pièces) : 24 paquets/s immobile, 35 en marchant et en tournant, environ 3 µs par tick sur le fil principal.

Depuis un plugin d'essayage (console) :

```text
shcompagnons preview Steve capybara 30 <UUID du mannequin>    au début de l'essai
shcompagnons react Steve                                      à chaque clic
shcompagnons preview stop Steve                               à la fin
```

## Dépendances

- Obligatoires : `packetevents`
- Optionnelles : `PlaceholderAPI`, `SHNetwork`

## Commandes

| Commande | Alias | Description | Permission |
|---|---|---|---|
| `/shcompagnons set <joueur> <type>` | `/shc`, `/compagnons` | Donne un compagnon et l'enregistre. | `shcompagnons.admin.set` |
| `/shcompagnons unset <joueur>` | `/shc`, `/compagnons` | Retire le compagnon. | `shcompagnons.admin.unset` |
| `/shcompagnons preview <type> [secondes]` | `/shc`, `/compagnons` | Essaie un compagnon sur soi (30 s), visible de soi seul, sans rien enregistrer. | `shcompagnons.admin.preview` |
| `/shcompagnons preview <joueur> <type\|current> [secondes] [entité]` | `/shc`, `/compagnons` | Aperçu que ce joueur est seul à voir, porté par lui ou par l'entité (UUID) : voir [Aperçu privé](#aperçu-privé). | `shcompagnons.admin.preview` |
| `/shcompagnons preview stop <joueur>` | `/shc`, `/compagnons` | Arrête l'aperçu d'un joueur. | `shcompagnons.admin.preview` |
| `/shcompagnons react <joueur>` | `/shc`, `/compagnons` | Le compagnon que le joueur voit comme le sien réagit comme à un clic, sans viser. | `shcompagnons.admin.react` |
| `/shcompagnons models` | `/shc`, `/compagnons` | Liste les modèles importés, leur nombre d'entités (dont animées) et leur taille. | `shcompagnons.admin.reload` |
| `/shcompagnons reload` | `/shc`, `/compagnons` | Recharge `config.yml`, `messages.yml` et `models/`. Si un fichier est invalide, ou si `config.yml` ne définit plus aucun compagnon, rien n'est remplacé. La base et `reseau.actif` demandent un redémarrage. | `shcompagnons.admin.reload` |
| `/shcompagnons info <joueur>` | `/shc`, `/compagnons` | Compagnon enregistré en base pour un joueur (en ligne ici ou sur un autre serveur, ou UUID). | `shcompagnons.admin.info` |

## Permissions

| Permission | Description | Par défaut |
|---|---|---|
| `shcompagnons.admin` | Toutes les sous-commandes de `/shcompagnons`. | `op` |
| `shcompagnons.admin.set` | Définir un compagnon à un joueur (`set`). | `op` |
| `shcompagnons.admin.unset` | Retirer le compagnon d'un joueur (`unset`). | `op` |
| `shcompagnons.admin.preview` | Montrer un aperçu privé d'un compagnon, sur soi ou à un joueur (`preview`). | `op` |
| `shcompagnons.admin.react` | Faire réagir le compagnon d'un joueur comme à un clic (`react`). | `op` |
| `shcompagnons.admin.reload` | Recharger la configuration (`reload`) et lister les modèles importés (`models`). | `op` |
| `shcompagnons.admin.info` | Voir le compagnon enregistré d'un joueur (`info`). | `op` |

## Placeholders

`%shcompagnons_current_pet_type%`, `%shcompagnons_current_pet_displayname%` : le compagnon équipé, jamais celui d'un aperçu.

### Menu « Mes compagnons »

`menu.yml` liste les cartes des compagnons des menus de cosmétiques, dans l'ordre d'affichage (compagnon du clic, du clic droit pour une carte à deux versions, nom, icône, permission). Ces placeholders donnent à un menu les cartes que possède le joueur, une par case, à la suite et sans cases vides :

| Placeholder | Valeur |
|---|---|
| `%shcompagnons_owned_amount%` | nombre de cartes possédées |
| `%shcompagnons_owned_<n>%`, `_<n>_right` | compagnon du clic, du clic droit (le même sans seconde version) |
| `%shcompagnons_owned_<n>_name%`, `_<n>_icon` | nom et icône de la carte (`placeholder-` comme matériau DeluxeMenus) |
| `%shcompagnons_owned_<n>_left_name%`, `_<n>_right_name` | noms des deux compagnons |
| `%shcompagnons_owned_<n>_variant%`, `_<n>_equipped` | `true` si la carte a deux versions, si c'est le compagnon du joueur |

Après la dernière carte possédée : texte vide (`false` pour `variant` et `equipped`). `/shcompagnons reload` relit `menu.yml`.

## Configuration

Fichiers par défaut, avec des valeurs d'exemple. Cliquez sur un fichier pour l'ouvrir :

<pre>
plugins/SHCompagnons/
├── <a href="src/main/resources/config.yml">config.yml</a>
├── <a href="src/main/resources/messages.yml">messages.yml</a>
├── <a href="src/main/resources/menu.yml">menu.yml</a>       cartes du menu « Mes compagnons »
└── <a href="src/main/resources/models/">models/</a>         modèles de compagnons (.txt), ceux du jar sont copiés s'ils manquent
</pre>

## Compilation

Java 25 et Maven :

```bash
mvn clean package
```

Le jar est généré dans `target/`.

---

<div align="center">

<sub>Développé par <b>Cry_Legende</b> pour le serveur <b>SkyHand</b> · Tous droits réservés</sub>

</div>
