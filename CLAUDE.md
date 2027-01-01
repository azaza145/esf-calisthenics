# ESF Calisthenics : suivi du projet

Application Android (Kotlin, Jetpack Compose) qui teste un athlète, le classe, adapte ses entraînements et le fait progresser jusqu'à des mouvements rares.
Ce fichier dit **ce qui est fait, ce qui reste et comment travailler ici**. À lire avant de commencer, à mettre à jour avant de finir.

**Dernière mise à jour : 1er janvier 2027** · `main` = PR 68 (boutons + et −, 0.9.1) · version 0.9.2 (code 11) · en cours : Google Play, test interne actif avec la 0.9.0

- [1. Où on en est](#1-où-on-en-est)
- [2. Prochaines étapes](#2-prochaines-étapes)
- [3. Ce qui est fait](#3-ce-qui-est-fait)
- [4. Pas encore testé, défauts connus](#4-pas-encore-testé-défauts-connus)
- [5. Décisions à respecter](#5-décisions-à-respecter)
- [6. Comment travailler dans ce dépôt](#6-comment-travailler-dans-ce-dépôt)
- [7. Tenir ce fichier à jour](#7-tenir-ce-fichier-à-jour)

## 1. Où on en est

| Sujet | État |
|---|---|
| Application | Complète pour une première version gratuite, sans serveur ni compte |
| Tests automatiques | Tout est vert sur la PR 60 (29/12) : 7 tailles d'écran, Android 8, 14 et 16, et l'athlète 3D, dessiné sur GitHub depuis la PR 39 |
| Téléphone d'ANWAR (Redmi Note 9, Android 12) | Version normale et « ESF Open » installées le 26/12 vers 15 h avec toutes les PR jusqu'à la 48. Pas de plantage au lancement ; athlète visible 7 s après la première ouverture, 2 s après la deuxième. Images par seconde, mémoire et chaleur : pas remesurées depuis le 25/12 (59 images/s sur Home, 334 Mo, 28 °C) |
| Google Play | Compte « ESF Calisthenics » (statut professionnel). Test interne actif avec la 0.9.0 depuis le 1/1/2027. Reste : fiche, formulaires, test fermé. Textes et réponses prêts |
| Vidéos et images du Play Store | Images de téléphone, de tablette et bannière refaites le 29/12 dans les couleurs sombres « Mystery », à valider par ANWAR. Vidéos du 24/12 : ancien design |
| Site web | Écrit le 31/12 (`site/`) : l'application, prix prévus, conditions, remboursement, vie privée. En ligne depuis le 31/12 : https://azaza145.github.io (dépôt `azaza145.github.io`, copie construite) et https://azaza145.github.io/esf-calisthenics/ (automatique) |
| iPhone | Le cœur du code est prêt, l'application n'est pas commencée (il faut un Mac) |

**Ce qui bloque la publication :** la fiche et les formulaires (ANWAR, étapes B et D). Le défaut 3D de Home (l'athlète ne revient pas toujours, vu sur l'émulateur du PC) a une réparation écrite le 1/1/2027, à vérifier sur le Redmi ou le PC.

## 2. Prochaines étapes

Dans l'ordre. **(ANWAR)** = lui seul peut le faire. **(Claude)** = faisable sans lui.

### A. Ne plus rien perdre quand Android ferme l'application (PR 21 et 22)
Sur un téléphone qui manque de mémoire, Android ferme l'application 3 à 27 s après qu'on la quitte, et ce qui était en cours était perdu. ANWAR l'a signalé le 24/12 : ses informations n'étaient pas gardées après l'inscription.
- [x] Sauvegarder chaque série dans `session.json` et reprendre pendant 6 h
- [x] Sauvegarder l'inscription dès la première lettre du nom (nom, look, réponses aux 7 tests) dans `draft.json`
- [x] Sauvegarder chaque test terminé de la vérification en direct et reprendre pendant 6 h
- [x] Version personnelle « ESF Open » où rien n'est verrouillé
- [x] **(Claude)** Tests GitHub verts, puis fusion
- [x] **(Claude + ANWAR)** Réinstaller les deux versions sur le Redmi, téléphone branché et déverrouillé
- [ ] **(ANWAR)** Quitter l'application en plein entraînement, la rouvrir : la séance doit revenir
- [ ] **(ANWAR)** Quitter l'application pendant l'inscription, la rouvrir : le nom et les réponses doivent revenir. À faire dans chaque application, car la normale et ESF Open ont chacune leur profil.
- [ ] **(ANWAR)** Parcourir ESF Open et signaler ce qui est encore verrouillé

### A bis. Âge, taille et poids (demande d'ANWAR du 24/12)
- [x] 4 formes de corps réalistes par sexe (plus lourd, plus léger, moins entraîné, plus âgé), mélangées en direct dans le 3D
- [x] Entraînements adaptés : poids changé depuis le test, sauts remplacés, repos, équilibre, hauteur de barre
- [x] Page « Body » à l'inscription, dans « Edit look » et dans les réglages ; éditeur en 3 onglets ; bouton « Train today »
- [x] **(Claude)** Tests GitHub verts, puis fusion
- [ ] **(ANWAR)** Sur le Redmi : bouger les curseurs, regarder si le 3D suit bien et sans ralentir, puis lire un plan d'entraînement

### A ter. Athlètes variés et vêtements (demandes d'ANWAR du 24/12)
- [x] Visages, peaux, cheveux, barbes, yeux et 20 vêtements qui se combinent : des milliers d'athlètes différents
- [x] Visage en gros plan proche de l'image envoyée par ANWAR (pores, taches de rousseur, yeux brillants, poils de barbe un par un)
- [x] « Edit look » : 24 athlètes tout prêts, « Surprise me », « Undo », garde-robe ; rivaux tous différents
- [x] **(Claude)** Tests GitHub verts, puis fusion
- [x] Premier regard dans l'application (émulateur du PC) : pas de plantage, visages crédibles, première apparition en 3,2 à 4,2 s puis 0,8 s, vêtement changé en 0,4 à 0,6 s
- [x] Corriger ce que ce regard a montré : marques sombres sur les hauts, taille des shorts et de la jupe, couleur de cheveux choisie qui grisonnait, bord dur des cheveux courts
- [x] Sur le Redmi : athlète visible en 2,4 s, 59 images par seconde, pas de plantage
- [x] Cheveux courts en relief, car ils ressemblaient à un bonnet dans l'application
- [ ] **(Claude)** Revoir les cheveux courts sur l'émulateur du PC, puis sur le Redmi (vitesse)
- [ ] **(ANWAR)** Dire ce qui plaît ou non dans les visages et les vêtements

### A quater. Demandes d'ANWAR du 24/12 au soir
- [x] L'athlète 3D montre chaque exercice dans Train, un par un, avec « Next », les étapes et le mode de comptage
- [x] Entraînements spéciaux différents chaque semaine
- [x] **(Claude)** Voir les mouvements dans l'application sur l'émulateur du PC : 14 exercices justes, 60 images/s, sans plantage
- [x] **(Claude + ANWAR)** Mesurer la fluidité, la chaleur et la mémoire sur le Redmi (Home, 25/12)
- [x] **(ANWAR)** Dire si les mouvements sont justes : « adjust the hands in the bar », « the position of the body also » (24/12)
- [x] **(Claude)** Premières corrections vues de près sur l'émulateur du PC (22 exercices, 24/12) : prise fermée juste en haut et en bas, mais mains décalées pendant les mouvements rapides, barre à travers le corps (chest-to-bar, straight-bar dip), ancienne pose sur Home
- [x] **(Claude)** Points corrigés revus sur l'émulateur du PC (24/12, commit 8e0ba08) : les mains restent sur la barre pendant tout le mouvement
- [x] **(Claude + ANWAR)** Installer cette version sur le Redmi (25/12)
- [ ] **(ANWAR)** Dire si les positions sont justes maintenant
- [x] **(Claude)** Choix du comptage vu sur l'émulateur du PC : gardé après fermeture, modifiable en cours de séance
- [x] **(Claude)** Vu sur l'émulateur du PC : couleurs lisibles de jour et de nuit ; voix lancée à l'ouverture, pas deux fois de suite, muette quand le téléphone l'est (sans l'entendre, car l'émulateur n'a pas de son)
- [ ] **(ANWAR)** Écouter la voix et regarder les couleurs sur le Redmi
- [x] Voix d'accueil : ANWAR a demandé le 25/12 une autre solution puissante qu'ElevenLabs. 72 phrases dites par Kokoro-82M (libre, Apache 2.0), une voix par niveau, `tools/welcome/voices.py`
- [ ] **(Claude)** Recherche sur X : besoins et critiques des applications de callisthénie (fil séparé)
- [x] « Near you » dans le Hub : parcs, barres, salles, groupes et compétitions cherchés dans Google Maps ou le navigateur ; lieux gardés ; « Make an event here »
- [x] **(Claude)** Carte du monde dans l'application avec la position approximative (demande d'ANWAR du 25/12) : parcs, lieux gardés, événements
- [ ] **(ANWAR)** Sur le Redmi : ouvrir « World map », toucher « Use my location » et regarder si les parcs affichés sont vrais
- [ ] **(ANWAR)** Garder la carte gratuite ou passer à Google Maps. Google demande un compte Google Cloud avec une carte bancaire et une clé ; afficher la carte est gratuit, la recherche de lieux est payante après 5 000 par mois.
- [ ] **(Claude)** Avant chaque publication : relancer « Park list » dans GitHub Actions sur une branche, pour des parcs à jour
- [ ] **(ANWAR)** Sur le Redmi : chercher un parc, le copier depuis Google Maps, le garder et créer un événement là
- [x] **(Claude)** Première version de la page pour vendre l'« Event Organizer Pass » (privée, 4,99 $/mois proposé)
- [ ] **(ANWAR)** Valider le prix, le nom et l'e-mail publics, puis ouvrir le compte Paddle
- [ ] **(Claude)** Code de déblocage du Pass dans l'application, et adresse web de la page

### A quinquies. Tous les mouvements et le matériel (demande d'ANWAR du 24/12, PR 31)
- [x] 129 mouvements de plus (289 en tout) : barres parallèles, anneaux, poteau, corde, espalier, élastique, lest, barre d'haltères
- [x] 48 mouvements dans Skills au lieu de 13, triés en Static, Dynamic et Weighted ; les 13 anciens n'ont pas changé
- [x] « What do you train with? » : matériel et poids du corps ou lest ; les circuits et les Gates s'adaptent
- [x] **(Claude)** Les chemins vers un skill et les entraînements spéciaux suivent aussi le matériel et le lest
- [ ] **(ANWAR)** Regarder les dessins et la 3D des nouveaux mouvements, dire lesquels sont faux
- [ ] **(ANWAR)** Dire si le lest doit changer l'Elo (aujourd'hui non)
- [x] **(Claude)** Compter les mouvements lestés comme les mêmes mouvements sans lest (caméra, poche, maintien)
- [x] **(Claude)** 3D pour ce qui bouge avec l'athlète : lest, cordes, élastiques, roue, anneaux qui s'écartent (52 mouvements de plus, 279 sur 285) ; les 6 derniers le 29/12 (PR 61)
- [ ] **(Claude + ANWAR)** Voir ces 52 mouvements sur l'émulateur du PC puis sur le Redmi

### A sexies. Demande d'ANWAR du 25/12
- [x] Voir comment se fait chaque exercice avant de le choisir : bibliothèque, créateur de circuits, plan de séance
- [x] Passeport d'athlète : après le test de niveau, à l'ouverture et dans le Hub
- [x] Musique d'accueil originale pour chaque niveau
- [x] Photo personnelle pour le passeport et le profil, placée sur le visage, modifiable ; le portrait dessiné reste par défaut
- [x] Recherche du visage essayée sur l'émulateur du PC avec 4 images de nos athlètes 3D (de près, de loin, sans visage) : bien placée, réglages gardés
- [ ] **(Claude + ANWAR)** L'essayer sur le Redmi avec une vraie photo
- [x] **(Claude)** Carte du monde avec la position de l'athlète (PR 36)
- [ ] **(Claude)** Voir le tout sur l'émulateur du PC, avec le 3D
- [ ] **(ANWAR)** Écouter les 4 musiques et dire si elles plaisent
- [ ] **(ANWAR)** Écouter les 4 voix et dire si elles plaisent

### A septies. Besoins des utilisateurs (demande d'ANWAR du 25/12 : se servir de toute la recherche)
- [x] Pause pour blessure ou maladie : séries gardées sans limite de temps, à partir de Home (carte du jour) ou des réglages (« Your health »)
- [x] Phrase claire sur la page caméra : la vidéo reste sur le téléphone, jamais gardée ni envoyée (vérifié dans le code) ; la bibliothèque caméra de Google envoie à Google des chiffres sur son usage, jamais d'image (ses conditions, trafic non mesuré)
- [ ] **(ANWAR)** Sur le Redmi : commencer une pause, regarder Home, puis revenir ; dire si les mots plaisent
- [x] Navigation plus simple à 4 onglets : essayée, puis **refusée par ANWAR le 25/12** (« i like what i have the simpler version is boring »). Les 5 onglets et toutes leurs pages restent.
- [x] Animations quand on navigue : onglets qui glissent, pages qui passent l'une sur l'autre, cartes qui réagissent au doigt, nombres qui montent, confettis
- [ ] **(ANWAR)** Sur le Redmi : dire si les animations plaisent et si quelque chose est trop lent

### A octies. S'adapter à tous les téléphones (demande d'ANWAR du 25/12, « le plus important »)
- [x] Pages dessinées hors de l'application en 7 tailles, puis corrigées : textes coupés, boutons hors de l'écran, pages trop larges, téléphone couché
- [x] Caméra : image à la bonne forme quand on tourne le téléphone, angles mesurés dans les vraies proportions
- [x] **(Claude)** Tests GitHub verts sur 7 tailles, Android 8 et Android 16. Ils ont montré qu'Android 8 restait bloqué sur la page du nom : corrigé
- [ ] **(ANWAR)** Sur le Redmi : tourner le téléphone, essayer le grand texte des réglages Android, dire ce qui est mal placé

### A nonies. Idées de la vidéo envoyée par ANWAR le 25/12
- [x] Pastille de la séance en haut de l'application, séance sur l'écran verrouillé, widget, athlète qui se remplit dans la semaine
- [ ] **(ANWAR)** Sur le Redmi : commencer une séance, verrouiller le téléphone et toucher le bouton ; ajouter le widget depuis les réglages

### A decies. Jours d'entraînement et première séance courte (suite de la recherche sur X, demande « continue » du 25/12, PR 43)
- [x] Choisir ses jours d'entraînement ; déplacer un jour manqué ou à venir en un geste depuis Home ; un jour de repos ne casse jamais la série
- [x] Première séance de 2 minutes avant le test de niveau : trois questions, puis pompes, squats et planche sans matériel
- [ ] **(ANWAR)** Sur le Redmi : choisir ses jours (Home, « This week »), puis déplacer celui d'aujourd'hui
- [ ] **(ANWAR)** Dire si le test de niveau doit rester le bouton principal pour un nouvel athlète, ou si la séance de 2 minutes doit passer devant
- [x] Ménager un poignet, un coude ou une épaule sensible (PR 46, faite sur le choix du coordinateur, ANWAR étant absent)
- [ ] **(ANWAR)** Sur le Redmi : Home, « Sore, injured or ill? », toucher « Shoulder », puis regarder l'entraînement et la quête ; dire si les exercices de remplacement plaisent

### A undecies. Téléphone en poche (signalé par ANWAR le 26/12 : « it said measured and don't capt the signal »)
- [x] Cause trouvée : 2 s seulement avant de compter, donc ranger le téléphone faisait deux « fautes » et arrêtait la série à 0, notée quand même « Measured ». L'ancien compteur ne sentait aucun squat (0 série sur 83 vrais enregistrements).
- [x] Nouveau compteur (PR 47) : 5 s pour ranger le téléphone, une vibration quand on peut commencer, un bip par répétition, l'écran s'éteint dans la poche ; rien de senti = « Nothing measured », jamais « Measured »
- [x] **(Claude + ANWAR)** L'installer sur le Redmi (26/12, lancement sans plantage, le reste à essayer)
- [ ] **(ANWAR)** Sur le Redmi, téléphone dans la poche avant : 10 squats, puis 5 tractions ou dips. Dire combien de bips ont été entendus.

### A duodecies. Free Flow et ce qu'il rapporte (demandes d'ANWAR du 26/12)
- [x] « Free Flow » dans Train : la caméra reconnaît 18 mouvements et 7 maintiens et les compte, « Next » passe au suivant, les noms se corrigent à la fin (PR 48)
- [x] **(Claude + ANWAR)** L'installer sur le Redmi (26/12, lancement sans plantage, le reste à essayer)
- [ ] **(ANWAR)** Sur le Redmi, téléphone au sol à 2-3 m, de côté : 5 pompes, 5 squats, puis 3 tractions ou dips. Dire quels noms étaient faux et si les bips suivent.
- [x] « Event Organizer Pass » : le téléphone compte pour chaque athlète d'un événement, comme un juge (PR 48, gratuit tant que le paiement n'existe pas)
- [ ] **(ANWAR)** Sur le Redmi, avec 2 ou 3 personnes : Hub, « Your events », créer un événement, « Judge everyone with this phone ». Dire si le compte est juste et ce qui ralentit.
- [x] ESF Pro : historique et analyse de la forme des séries Free Flow (PR 48). Ouvert à tous tant que Pro n'est pas vendu ; compter reste gratuit
- [ ] **(ANWAR)** Sur le Redmi, après un Free Flow : « See your history and form ». Dire si les remarques sur la forme sont justes.

### A terdecies. Un ESF Pro que l'on veut acheter (demande d'ANWAR du 26/12, 15 h 45, en 5 parties)
- [x] 1. « Next Move » (PR 49) : l'entraînement lu comme une partie d'échecs, les 3 meilleurs coups, les muscles à travailler, comment les sentir, 102 muscles en 3D avec leurs noms
- [x] 2. « Doc Kairo » (PR 51) : un compagnon avec sa chambre en 3D (« The Loft »), qui montre chaque mouvement au niveau de l'athlète, prévoit la séance, répond, raconte son histoire et fait sa série pendant le repos
- [x] 2 bis. L'athlète 3D aux couleurs de la photo (`PhotoAthlete.kt`, PR 58) : avec accord, la peau et les cheveux sont lus sur le téléphone, puis corrigés à la main. Le visage n'est pas copié
- [ ] **(ANWAR)** Sur le Redmi : Hub, passeport, « Change my photo », « OK, read the colours ». Dire si les couleurs sont proches.
- [x] 3. Compter presque tout (PR 57) : par le rythme, 45 exercices de plus dans la poche et 153 à la caméra ; chaque nombre dit s'il est sûr ; durée des répétitions et énergie estimée
- [ ] **(ANWAR)** Sur le Redmi : un entraînement avec « Pocket », puis un avec « Camera ». Compter aussi dans sa tête et dire les écarts, surtout pompes et fentes.
- [x] 4. « Matches » (PR 58) : passeport scanné par QR code, clé du juge, points ouverts (difficulté, technique, amplitude, enchaînement, repos), décisions justifiées dans un journal scellé, résultat signé pour le passeport
- [x] Carte de licence dans l'esprit de Hunter x Hunter (« and the hxh card », 28/12) : recto avec photo, numéro et niveau, verso avec QR code et records, puis l'historique ; dessin original, aucun signe de la série
- [ ] **(ANWAR)** Sur le Redmi : Hub, « Athlete passport », retourner la carte. Dire si elle plaît.
- [ ] **(ANWAR)** Avec un deuxième téléphone : Hub, « Matches », créer un match, scanner le passeport de l'autre, juger, puis lui donner son résultat. Dire si les points paraissent justes.
- [x] Souplesse et mobilité : 2 entraînements spéciaux de plus, 18 étirements en 3D ; muscles qui aident et qui s'opposent ; ce qui suit chaque « meilleur coup » (PR 58)
- [ ] **(ANWAR)** Sur le Redmi : Train, « Flexibility », charger la séance. Dire si les positions sont justes.
- [x] Angles des articulations, gauche et droite (`JointRead.kt`, dans Ultra), et Doc Kairo qui corrige après chaque série de Free Flow (PR 58), puis après une série filmée dans un entraînement (`SetWatch.kt`, PR 61)
- [ ] **(ANWAR)** Sur le Redmi : Doc Kairo, activer « Trains with you », puis Free Flow, téléphone bien de côté : 6 squats, « Next ». Dire si sa remarque et l'angle du genou paraissent justes.
- [x] Vrai repos entre les séries (`RealRest.kt`), le téléphone apprend le rythme de l'athlète (`CountBook.kt`), page « How well the phone counts » dans les réglages (PR 58)
- [ ] **(ANWAR)** Sur le Redmi : un entraînement compté par le téléphone, corriger les nombres faux avant « Submit ». Dire si le repos annoncé à la fin est juste.
- [x] 5. Trois niveaux, Free, Pro et Ultra (PR 58, demande du 28/12), code de déblocage signé, rapport d'athlète en PDF. Caché tant que rien n'est vendu
- [ ] **(ANWAR)** Valider les prix proposés : Ultra 9,99 $/mois ou 59,99 $/an, Event Organizer Pass 4,99 $/mois
- [x] **(ANWAR)** Créer la clé des codes sur son propre PC avant la première vente (`docs/RELEASE.md`, partie 6) et la garder secrète
- [ ] **(Claude + ANWAR)** Installer les PR 49 à 61 sur le Redmi
- [ ] **(ANWAR)** Sur le Redmi : Home, « Doc Kairo », dire comment on se sent, puis « Train with Kairo » et une série. Dire si le personnage plaît et si ses mots sonnent juste.
- [ ] **(ANWAR)** Sur le Redmi : Home, « Next Move », « Open the 3D body » : tourner, zoomer, toucher un muscle, essayer « Wake it up ». Dire si c'est fluide et si les conseils paraissent justes.

### A quindecies. Juger chaque répétition (demande d'ANWAR du 29/12, d'après une vidéo Instagram)
- [x] Note sur 10 pour chaque répétition avec ses raisons, angles et trajectoire en direct, « empreinte de mouvement » unique à partager ; toucher une note montre tout le calcul (`RepJudge.kt`, `RepWhy.kt`, `LiveTrace.kt`, `MovementPrint.kt`)
- [ ] **(ANWAR)** Sur le Redmi, Free Flow, téléphone bien de côté : 5 pompes propres, puis 3 exprès trop courtes. Dire si les notes baissent au bon moment et si l'empreinte plaît.

### A sexdecies. Idées des animes (demande d'ANWAR du 30/12, « swarm my app »)
- [x] 6 reels regardés, 31 animes d'entraînement étudiés (`docs/ANIME_STUDY.md`), puis « Your saga » dans le Hub : Your arc, Ten Seconds, Your chapter, Comebacks, Inside you, The Yard
- [ ] **(ANWAR)** Sur le Redmi : Hub, « Your saga », ouvrir les six pages. Dire laquelle plaît, laquelle ennuie, et si une image met trop de temps à apparaître.
- [ ] **(ANWAR)** Choisir le fond des pages : la grande salle (par défaut) ou « The Yard »

### A quaterdecies. Grande mise à niveau (demande d'ANWAR du 28/12, 10 parties)
Audit du 28/12 fait dans le code. Parties 2 à 6 et 8 : fil « ESF Pro » (PR 49 et suivantes). Parties 1, 7, 9 et 10 : fil du film.
- [x] Données : copie de secours de chaque fichier et sauvegarde chiffrée à emporter (Réglages, « Backup » ; page d'accueil, « I have a backup »)
- [ ] **(Claude + ANWAR)** Sur le Redmi : enregistrer une sauvegarde **avant** de passer à la version Google Play, puis la rouvrir dedans
- [x] **(Claude)** Liens d'événement, de défi, d'ami et de club signés avec la clé du téléphone (`LinkSeal.kt`, PR 60) : lien changé refusé, autre téléphone = question, seul le téléphone de l'organisateur envoie le classement
- [ ] **(ANWAR)** Avec un deuxième téléphone : créer un événement, envoyer l'invitation par WhatsApp, renvoyer un résultat, puis le classement. Dire si un message inattendu apparaît.
- [x] **(Claude)** Partie 1 : ambiance sombre et dramatique, originale, du matin au soir (grande salle, `Hall.kt`, PR 58)
- [x] **(Claude)** Partie 7 : amis suivis, leurs nouvelles et clubs, sans serveur (PR 59)
- [ ] **(ANWAR)** Avec un deuxième téléphone : Hub, « Friends », envoyer ses nouvelles par WhatsApp, ouvrir le lien reçu et suivre l'autre
- [ ] **(ANWAR)** Partie 9 : sponsors et dons, rouverts par sa demande du 28/12 ; il faut d'abord un compte de paiement

### A septdecies. Un vrai classement (demande d'ANWAR du 31/12)
- [x] « People » dans Compete : amis, club, matchs jugés, et d'où vient chaque nombre
- [ ] **(ANWAR)** Avec un deuxième téléphone : échanger ses nouvelles, puis Compete, « People »
- [x] **(ANWAR)** Projet Supabase créé (Irlande, gratuit), clé publique envoyée
- [x] **(Claude)** Règles de la base et contrôle des signatures, testés hors de Supabase (`server/supabase/README.md`)
- [x] **(ANWAR)** `001_ranking.sql` lancé sur Supabase (31/12)
- [x] **(ANWAR)** Fonction `ranking` installée et comptes anonymes permis (31/12)
- [ ] **(ANWAR)** Lancer `002_reports.sql` dans l'éditeur SQL
- [x] **(Claude)** « Worldwide » dans Compete, « People » : rejoindre sans e-mail, résultats jugés seulement, saisons d'un mois, signaler, partir en effaçant tout
- [ ] **(ANWAR + 2 personnes)** Avec trois téléphones : chacun rejoint, un match jugé, chacun scanne son résultat. Un compte de juge neuf attend 7 jours : c'est voulu
- [ ] **(Claude)** Avant de l'allumer sur Google Play (`worldBoard=true`) : relire la politique et `docs/DELETE_ACCOUNT.md` (écrits le 31/12), donner les réponses « Data safety » préparées, groupes d'âge et de poids seulement si l'athlète le veut

### A octodecies. Site web et vente (demande d'ANWAR du 31/12)
- [x] **(Claude)** Site avec ce que Paddle demande : produit, prix, conditions, remboursement, vie privée, contact
- [x] **(ANWAR)** GitHub Pages activé, dépôt public `azaza145.github.io` créé, car Paddle refuse une adresse avec un chemin
- [ ] **(Claude)** Après chaque changement de `site/` ou de la politique : `python3 site/build.py DOSSIER`, puis copier dans le dépôt `azaza145.github.io`
- [x] **(Claude)** Grand bouton du site cliquable : il écrit un e-mail pour devenir testeur, car l'application n'est encore nulle part en public
- [ ] **(Claude)** Quand l'application est sur Google Play : mettre son adresse dans `PLAY` (`site/build.py`), le bouton l'ouvre alors
- [ ] **(ANWAR)** Valider les prix en dollars écrits sur le site
- [x] **(ANWAR)** Compte Paddle ouvert (31/12)
- [ ] **(ANWAR)** Faire accepter `azaza145.github.io` par Paddle (My account, Settings, Website approval) ; sinon, acheter un nom de domaine
- [x] **(Claude)** Boutons d'achat, code fait tout seul par Supabase, renouvellement par l'application : écrits et **éteints** (`site/shop.json` vide)
- [x] **(ANWAR)** Clé des codes gardée comme secret dans Supabase : oui (31/12), compte « Sandbox » de Paddle ouvert
- [x] **(ANWAR + Claude)** Achat d'essai réussi dans le « Sandbox » de Paddle (31/12) : paiement, fonction Supabase, code signé avec la clé d'ANWAR
- [ ] **(ANWAR)** Vrai compte Paddle : le site est approuvé, il manque un justificatif d'adresse autre que la carte d'identité. ANWAR trouve ces papiers trop lourds (31/12) : question posée à Paddle, l'application gratuite passe d'abord. Sinon, piste PayPal et Cash Plus, codes faits à la main
- [x] **(Claude)** Vente au Maroc par virement (demande d'ANWAR du 1/1/2027) : page de commande en français et en arabe, outil `tools/unlock/sell.py` pour le PC. **Éteinte** (`site/maroc.json`)
- [x] **(ANWAR)** Prix en dirhams choisis (1/1/2027) : Pro 129 DH pour 3 mois ou 299 DH par an, Ultra 249 ou 599 DH, Organizer Pass 129 DH pour 3 mois
- [x] **(ANWAR)** Compte bancaire à son nom ; règles confirmées (1/1/2027) : virement arrivé dans les 7 jours, code en 48 h, remboursement pendant 14 jours
- [ ] **(ANWAR + Claude)** Une vente d'essai sans argent sur le Redmi, avec « ESF Codes » et `sell.py`
- [ ] **(ANWAR)** Régler son statut (auto-entrepreneur, à vérifier) avant la première vente
- [ ] **(Claude)** Ouvrir cette page seulement quand une version de l'application qui accepte les codes est publique : `docs/RELEASE.md`, partie 6
- [ ] **(ANWAR)** Double sécurité sur Supabase et GitHub
- [ ] **(Claude + ANWAR)** Installer « ESF Codes » sur le Redmi (`:app:assembleCodes`), acheter avec la carte d'essai sur https://azaza145.github.io/try/ et coller le code
- [ ] **(ANWAR + Claude)** Refaire la même chose dans le vrai compte, avec un vrai achat remboursé : `docs/RELEASE.md`, partie 6. Supprimer ensuite le dossier `try/` du site

### B. Préparer Google Play
- [x] **(ANWAR)** Inscription, 25 $ et pièce d'identité envoyée (29/12)
- [x] **(ANWAR)** Application créée dans la Play Console, test interne actif avec la 0.9.0 (1/1/2027)
- [x] **(ANWAR)** Choisir le nom public et l'e-mail visible dans la politique de confidentialité
- [x] **(Claude)** Mettre ces deux informations dans `docs/PRIVACY_POLICY.md`
- [x] **(Claude)** Politique à une adresse publique : `docs/PRIVACY_POLICY.md` sur GitHub, car ce dépôt est public (vérifié le 29/12). **S'il devient privé, l'adresse ne marche plus** : la publier ailleurs avant.
- [x] **(Claude)** Mettre l'adresse dans `PRIVACY_URL` (`app/build.gradle.kts`). Vide, le lien est caché dans les réglages.
- [x] **(ANWAR)** Clé de signature créée (1/1/2027)
- [ ] **(ANWAR)** Garder une copie de la clé hors du PC
- [ ] **(ANWAR)** Valider les 8 images et la bannière du 29/12
- [x] **(Claude)** Textes, politique et réponses « Data safety » vérifiés avec le code (PR 37). La réponse n'est plus « aucune donnée » : la caméra Google (MediaPipe) envoie à Google des mesures d'utilisation, jamais les images.
- [x] **(Claude)** Images pour tablette : facultatives chez Google, reprises par GitHub à chaque changement (`tablets` dans `walk.py`)
- [x] **(Claude)** Images de téléphone refaites avec l'athlète 3D et le design sombre (`tools/store/pictures.py`, `docs/STORE_LISTING.md`)
- [x] **(Claude)** Après la PR 36 : ajouter la carte et la position approximative à la description et aux réponses « Data safety »
- [ ] **(ANWAR)** Accepter ces mesures de Google, ou demander à Claude d'essayer de les bloquer

### C. Vrais essais sur téléphone, avant l'envoi
- [ ] **(ANWAR)** Mode caméra : faire quelques répétitions et vérifier le compte. **Le plus important : jamais essayé avec une vraie personne.**
- [ ] **(ANWAR)** Pages d'accueil, puis un entraînement complet
- [ ] **(ANWAR)** Enregistrer une vraie vidéo de preuve et la partager
- [ ] **(ANWAR)** Capteurs : mode poche, tempo avec le téléphone au sol, maintien. Mode d'emploi : `docs/TESTING_ON_PHONE.md`.
- [ ] **(ANWAR)** Jouer une Gate en entier et dire si elle est trop facile ou trop dure
- [ ] **(Claude)** Corriger ce que ces essais révèlent

### D. Test fermé, obligatoire pour un compte personnel neuf
- [ ] **(Claude)** Construire le fichier signé `.aab` avec un `versionCode` jamais utilisé
- [ ] **(ANWAR)** L'envoyer dans la Play Console, activer Play App Signing
- [ ] **(ANWAR)** Remplir les formulaires. Réponses prêtes : `docs/STORE_LISTING.md`, `docs/DATA_SAFETY.md`, `docs/PLAY_LAUNCH_CHECKLIST.md`.
- [x] **(Claude)** Endroit pour les avis dans l'application : Hub, « Help us improve » (demande d'ANWAR du 1/1/2027), un message prêt à envoyer par e-mail ou autrement
- [x] **(Claude)** Formulaire Google créé dans le compte d'ANWAR (1/1/2027), réponses dans son Google Sheets (à télécharger en Excel), lien dans `FORM` (`site/build.py`)
- [ ] **(ANWAR)** Sur le Redmi : Hub, « Help us improve », écrire un avis et l'envoyer. Dire s'il arrive bien
- [ ] **(ANWAR)** Trouver **15 à 20 testeurs** Android. Google en demande au moins 12, inscrits **14 jours de suite**. Envoyer l'APK à un ami ne compte pas : il doit s'inscrire au test sur Google Play.
- [ ] **(Claude)** Publier une ou deux mises à jour pendant ces 14 jours, selon les retours

### E. Lancement public
- [ ] **(ANWAR)** Demander l'accès à la production (réponse en 7 jours environ)
- [ ] Ouvrir à 10-20 % des gens, surveiller les plantages (< 1,09 %) et les blocages (< 0,47 %), puis passer à 100 %
- [ ] **(ANWAR)** Publier la vidéo et des vidéos courtes avec de vraies personnes sur TikTok, Reels et Shorts, dès le test fermé

Compter **au moins 3 semaines** entre l'ouverture du compte et la sortie publique.

### F. Après le lancement
1. **Vitesse et finitions du 3D** : voir les défauts de la partie 4. Pistes : transitions entre les poses, mains qui tiennent la barre, vêtements plus variés.
2. **Liens de défi** : un domaine web pour que les liens s'ouvrent depuis WhatsApp, et un QR code sur la carte.
3. **Serveur** : chat des événements avec signalement, blocage et exclusion, carte publique des événements, vrai classement entre personnes, équipes en ligne, sauvegarde entre téléphones, contrôle des vidéos de preuve. Demande un compte utilisateur, une nouvelle politique de confidentialité et une page de suppression du compte.
4. **Vendre ESF Pro** : il faut un compte marchand, que Google ne propose pas au Maroc (vérifié le 23/12/2026). Sans lui : vendre des codes sur un site avec Paddle, `store=code` et `unlockKey` (PR 58). Voir `docs/MONETIZATION.md`.
5. **iPhone** : `docs/IOS_PLAN.md`. Il faut un Mac et 99 $ par an.
6. **IA de reconnaissance des répétitions** : `docs/AI_PLAN.md`. Il faut d'abord des données d'utilisateurs volontaires.

### Idées proposées, pas encore acceptées par ANWAR
- Plus de 4 thèmes de Gates et plus de 6 enquêtes, pour moins de répétition
- Épreuve de classe et rival mystère (`docs/STORY_IDEAS.md`)
- Paiement : Google Play ne paie pas les vendeurs au Maroc. Piste : vente sur un site avec Paddle, sans achat ni lien direct dans l'application.

### En pause
- **Sponsors** : rouverts par ANWAR le 28/12. Fait : événements « Sponsored » avec comptes ouverts, lien vidéo en direct et dossier d'athlète pour un sponsor, sans argent dans l'application (choix du coordinateur et de Claude, réponse d'ANWAR attendue). Dons et financement participatif : en attente. Au Maroc, la loi 18-18 (associations autorisées) et la loi 15-18 (plateformes agréées) les encadrent, lu sur le web le 28/12, à vérifier avec un juriste.

## 3. Ce qui est fait

### Fonctions, par onglet
| Onglet | Contenu |
|---|---|
| **Entrée** | Nom, création de l'athlète, test de niveau en 7 exercices (ou d'abord une séance de 2 minutes, `QuickStart`), puis circuit de vérification. Catégories : Beginner, Intermediate, Advanced, Legend. |
| **Home** | « Doc Kairo », le compagnon (`KairoScreen.kt`, `core/domain/companion`, aussi dans le Hub et dans Train) ; « Next Move » (`NextMove.kt`, aussi dans le Hub et après chaque entraînement) et les 102 muscles en 3D (`Muscle3D.kt`) ; athlète 3D, niveau, Elo, série de jours, séance du jour, semaine et jours d'entraînement (`TrainingDays.kt`) |
| **Train** | « Free Flow » : la caméra reconnaît le mouvement et le compte (`FreeFlow.kt`) ; circuits Strength, Endurance et Hybrid adaptés au niveau ; l'athlète 3D montre chaque exercice, un par un ; entraînements spéciaux renouvelés chaque lundi ; exercices remplacés pour ménager un poignet, un coude ou une épaule (`JointCare.kt`) ; répétitions comptées par le téléphone (`WorkoutCounting.kt` dit quel mode convient à quel exercice) ; tendons, explosivité, coordination, freestyle 360 ; souplesse et mobilité, 18 étirements (`Mobility.kt`) ; bibliothèque de 307 exercices ; choix du matériel et du lest (`GearFit.kt`) ; exercices et circuits personnels |
| **Compete** | « People » : seulement de vraies personnes (`RealBoard.kt`) ; classement Elo et duels contre 40 rivaux simulés, tournois, 24 records du monde, rangs I à V par exercice |
| **Skills** | 48 mouvements en 3 familles (Static, Dynamic, Weighted), un chemin d'entraînement pour chacun, notes de maîtrise. Elite : 19 mouvements. Rare : Full planche. Ultra rare : Maltese, cachée jusqu'à Legend. |
| **Hub** | « Your saga » (`SagaScreens.kt`), quête du jour, Gates, enquête de la semaine, Shadow squad, « Your own case », profil et personnalité, niveaux, saison, défi de la semaine, amis (`Friends.kt`), club (`Clubs.kt`), événements personnels (`OwnEvents.kt` : invitation, classement, lieu, exclusion, sans serveur ; `JudgeScreen.kt` : un seul téléphone juge tout le monde), lieux et groupes proches (`NearYou.kt`), carte du monde (`WorldMap.kt`), boutique, carte et vidéo à partager, tentative de record, avis (`FeedbackScreen.kt`), réglages |

Contrôle honnête des répétitions : caméra, capteur de proximité, téléphone en poche ou capteur d'inclinaison. Les résultats impossibles sont signalés.

### Historique
| Date | Étape | PR |
|---|---|---|
| 16/12 | v1 à v3 : test, XP, Elo, circuits, mouvements, vérification, tournois, records du monde | avant GitHub |
| 22/12 | v4 à v7 : athlète 3D humain, nouvelle entrée, silhouettes, test de niveau fiable avec capteurs et caméra | avant GitHub |
| 23/12 | Tests automatiques GitHub, documents Play Store | 1, 2 |
| 23/12 | v8 : style anime, Hub, partage, ESF Pro, tentative de record, cœur prêt pour iOS | 3 |
| 23/12 | Nom demandé en premier, cheveux du portrait, protection contre les plantages 3D | 4, 5, 6 |
| 23/12 | Athlète réaliste fait avec MakeHuman et Blender | 7 |
| 23/12 | Rangs I à V, bibliothèque, exercices personnels, créateur de circuits | 8, 9, 10 |
| 23/12 | Idées inspirées de Solo Leveling et Detective Conan | 11, 12 |
| 23/12 | Message après chaque entraînement, mouvement montré pendant l'effort | 13 |
| 23/12 | Chemins vers chaque mouvement, entraînements spéciaux, personnalité, profil élite, niveaux | 14, 15 |
| 23/12 | Moteur 3D gardé entre les écrans : retour en 1 s au lieu de 3 à 4 s | 16 |
| 23/12 | Première version gratuite pour Google Play | 17 |
| 23/12 | Un entraînement terminé ne fait jamais baisser l'Elo | 18 |
| 23/12 | Caméra réparée dans la version finale, pages d'accueil, clavier | 19 |
| 24/12 | Toutes les fonctions testées une par une : vidéo, bouton Retour, thème clair, grand texte | 20 |
| 24/12 | ESF Open, entraînement qui survit à la fermeture | 21 |
| 24/12 | Inscription et vérification gardées quand Android ferme l'application ; ce fichier de suivi | 22 |
| 24/12 | Âge, taille et poids : corps 3D et entraînements ; écrans plus simples | 23 |
| 24/12 | « Count live » : chaque exercice d'un entraînement compté par le téléphone (caméra, visage, poche, maintien, toucher) | 24 |
| 24/12 | Événements personnels : invitation par message, classement privé, exclusion, lien de groupe, lieu | 24 |
| 24/12 | Fermeture possible à la réouverture, quand Android montre l'écran de démarrage sans logo | 25 |
| 24/12 | L'athlète 3D exécute chaque exercice dans Train, un par un ; entraînements spéciaux différents chaque semaine | 26 |
| 24/12 | Mains fermées sur la barre, poteaux à l'écart du corps, bouton Next visible sans défiler, recherche de la bibliothèque | 28 |
| 24/12 | Athlètes variés : visages, cheveux, barbes, 20 vêtements, galerie, « Surprise me », rivaux différents | 27 |
| 24/12 | « Near you » : parcs, groupes et compétitions cherchés dans l'application de cartes ou le navigateur, lieux gardés | 29 |
| 24/12 | Mains qui serrent pendant tout le mouvement, poids du corps sous la barre ou au-dessus des mains, muscle-up et demi-tours redessinés ; postures corrigées ; comptage choisi une fois pour tout l'entraînement ; couleurs selon l'heure ; voix d'accueil | 30 |
| 25/12 | Vêtements mieux ajustés, couleur de cheveux choisie gardée, cheveux courts plus doux au front | 33 |
| 25/12 | Cheveux courts en relief (couches de petites mèches), ligne de cheveux naturelle | 35 |
| 24/12 | 129 mouvements, 35 skills, choix du matériel et du lest | 31 |
| 25/12 | Carte du monde avec parcs, position approximative, lieux gardés et événements | 36 |
| 26/12 | Carte : 69 472 villes dans l'application, parcs proches groupés avec leur nombre | 44 |
| 25/12 | Pause pour blessure ou maladie, vie privée expliquée sur la page caméra | 38 |
| 25/12 | Exercice montré avant de le choisir, passeport d'athlète, musique et voix par niveau, anneaux plus ronds | 34 |
| 26/12 | Athlète 3D préparé dès l'ouverture et gardé sur le téléphone, moteur 3D lancé en même temps, baseline profile ; blocage au lancement corrigé ; 3D dessiné sur GitHub à chaque changement | 39 |
| 26/12 | Premier athlète d'un nouvel utilisateur préparé pendant qu'il tape son nom ; nouvelle coupe ou barbe affichée plus tôt | 45 |
| 25/12 | Quitter une page avant la première image 3D ne bloque plus l'application : athlète dessiné une partie à la fois (10 essais sur 10 sur l'émulateur du PC) | 32 |
| 25/12 | Chemins vers un skill et entraînements spéciaux selon le matériel et le lest | 40 |
| 25/12 | 52 mouvements de plus en 3D, avec le matériel qui bouge (lest, élastiques, cordes, anneaux) | 42 |
| 25/12 | Page Google Play : textes, politique et réponses vérifiés avec le code, images de tablette, README et feuille de route à jour | 37 |
| 25/12 | Animations de navigation, toutes les tailles de téléphone, séance en pastille, sur l'écran verrouillé et en widget, athlète de la semaine | 41 |
| 25/12 | Jours d'entraînement, jour manqué déplacé en un geste, première séance de 2 minutes avant le test | 43 |
| 26/12 | Entraînements, chemins, Gates et quêtes qui ménagent un poignet, un coude ou une épaule sensible | 46 |
| 26/12 | Téléphone en poche : temps pour le ranger, bip par répétition, squats enfin comptés, plus jamais « Measured » quand rien n'est senti | 47 |
| 26/12 | Free Flow : la caméra reconnaît le mouvement, le compte, et l'entraînement se corrige puis s'enregistre | 48 |
| 26/12 | Le téléphone de l'organisateur juge un événement : liste de noms, compte à la caméra, décision, classement en direct | 48 |
| 26/12 | Historique et forme des séries Free Flow : meilleure série, distance de chaque répétition, rythme, conseils | 48 |
| 26/12 | Next Move : analyse de l'entraînement comme aux échecs, 3 meilleurs coups, objectif, secrets ; 102 muscles en 3D avec leur page et un exercice pour les sentir | 49 |
| 28/12 | Doc Kairo : compagnon avec sa chambre 3D, ses plans, ses réponses, son histoire, et ses séries pendant le repos | 51 |
| 28/12 | Les 4 adversaires des Gates en images originales, avec le bilan de l'athlète contre chacun | 59 |
| 28/12 | Compter par le rythme, dans la poche et à la caméra : 181 des 200 exercices à répétitions | 57 |
| 28/12 | Matches : passeport en QR code, juge avec ses raisons, points ouverts, résultat signé, carte de licence | 58 |
| 28/12 | Free, Pro et Ultra : page des niveaux, codes de déblocage signés, rapport d'athlète en PDF | 58 |
| 28/12 | Souplesse et mobilité, muscles qui aident et s'opposent, suite de chaque exercice | 58 |
| 29/12 | Couleurs de la photo pour l'athlète 3D ; angles des articulations, gauche et droite ; vrai repos, rythme appris, page sur la précision du comptage | 58 |
| 29/12 | Progression protégée : copie de secours de chaque fichier, sauvegarde chiffrée à emporter sur un autre téléphone | 58 |
| 28/12 | Amis et clubs sans serveur, par un lien ; sponsors et comptes ouverts d'un événement, lien vidéo en direct ; accord de chaque athlète avant la caméra | 59 |
| 28/12 | Exploits à partager en carte, dossier d'athlète pour un sponsor (PDF ou texte) | 59 |
| 29/12 | Liens d'ami, de club, d'événement et de défi signés par chaque téléphone, avec un message clair pour un lien changé ou un autre téléphone | 60 |
| 29/12 | Kairo corrige aussi après une série filmée dans un entraînement ; les 6 derniers mouvements en 3D, dessins de swing 90, 270, 360, alley-oop et shrimp flip corrigés | 61 |
| 29/12 | Note sur 10 pour chaque répétition, angles et trajectoire en direct, empreinte de mouvement à garder et partager | 63 |
| 30/12 | « Your saga » : objectif avec une date, dix secondes par jour pendant un an, semaine en page de manga, carnet des retours, intérieur du corps, parc peint selon la saison | 64 |
| 31/12 | « People » dans Compete : amis, club et matchs jugés, sans rival inventé ; les rivaux simulés s'appellent partenaires d'entraînement | 65 |
| 31/12 | Voix d'accueil aussi pour qui commence par la séance de 2 minutes ; musique et voix préparées sans bloquer l'affichage | 65 |
| 31/12 | Site web gratuit : l'application, les prix prévus, conditions, remboursement et vie privée | 65 |
| 31/12 | Vente par le site avec Paddle, éteinte : achat, code fait tout seul, renouvellement par l'application | 66 |
| 29/12 | Google Play : politique avec contact et adresse publique, textes et réponses à jour, images dans le design sombre ; « Delete my data » efface aussi la clé du téléphone | 62 |
| 29/12 | Grande salle derrière les pages, avec une horloge à l'heure réelle ; couleurs « Mystery » la nuit | 58 |

Détail par version : `CHANGELOG.md`.

### Demande d'ANWAR du 23/12 en 8 points
Les points 1 à 7 sont faits (PR 13 à 15). Le 8, les sponsors, a été rouvert par ANWAR le 28/12.

### Fichiers hors du dépôt
Dans les fichiers du projet, dossier `play-store/` : vidéos verticale et horizontale de 32 s, 8 images, bannière, icône, et `film-source/` pour refaire les vidéos.

## 4. Pas encore testé, défauts connus

**Jamais testé en vrai**
- Sauvegarde chiffrée et copie de secours : règles testées (`V34ProgressSafeTest`), page utilisée seulement sur l'émulateur GitHub ; durée du calcul de la clé sur le Redmi inconnue
- Compte des répétitions d'une vraie personne à la caméra, au test de niveau comme en entraînement (sur GitHub, seulement avec un athlète simulé)
- Capteurs de proximité et d'inclinaison (testés seulement avec des signaux simulés)
- Téléphone en poche (PR 47) : squats vérifiés sur 83 vrais enregistrements d'une base publique, avec d'autres téléphones que le Redmi (82 justes à une répétition près, 75 exacts). Tractions, dips et burpees : seulement avec des signaux fabriqués, jamais avec une vraie personne. Bips, vibrations et écran éteint dans la poche : jamais essayés sur un vrai téléphone. En marchant ou en se reposant, 2 à 13 % des essais de 30 s comptent une fausse répétition.
- Free Flow (PR 48) : jamais essayé avec une vraie caméra. Pompes, squats, fentes, sit-ups et jumping jacks vérifiés sur les points du corps de vraies personnes filmées (base publique : 305 séries sur 311 bien nommées, 294 justes à une répétition près, et les règles ont été réglées sur ces mêmes enregistrements). Barre, dips, équilibre et maintiens : seulement avec les dessins de l'application. Deux personnes dans l'image : jamais essayé.
- Juge d'un événement (PR 48) : règles testées (`V33EventJudgeTest`), pages utilisées hors de l'application avec un athlète simulé ; jamais essayé avec de vraies personnes ni plusieurs personnes autour de l'athlète, que la caméra pourrait confondre.
- Forme des répétitions (PR 48) : limites réglées sur les points du corps de vraies personnes filmées (304 séries), mais personne n'avait jugé leur forme : on ne sait pas si une remarque est toujours juste. Jamais essayé avec la caméra d'un téléphone.
- Notes des répétitions et empreintes (PR 63) : règles testées (`V49RepJudgeTest`) et pages dessinées hors de l'application en 5 formats, avec des mouvements simulés seulement. Jamais avec une vraie personne filmée ; aucun entraîneur n'a comparé les notes aux siennes. Vitesse du dessin sur le Redmi inconnue.
- « Your saga » (PR 64) : règles testées (`V50` à `V55`), pages dessinées hors de l'application en 9 formats ; jamais sur un vrai téléphone. Peindre une image prend 0,2 à 3,5 s sur le serveur, durée sur le Redmi inconnue. Textes et plans des semaines relus par Claude seulement, ni par un entraîneur ni par un médecin. Les jours changent à minuit UTC. Un skill raté puis réussi est rarement vu, car les essais ratés ne sont pas gardés.
- Angles et gauche/droite : limites réglées sur 304 séries de vraies personnes filmées (points du corps, pas de téléphone) ; aucun angle comparé à une vraie mesure. Une seule caméra se trompe souvent de 15 à 30° (`docs/FREE_FLOW.md`).
- Vrai repos et apprentissage du rythme : règles testées (`V45CountBookTest`), page dessinée hors de l'application en 3 formats ; jamais essayés pendant un vrai entraînement.
- Couleurs lues sur une photo : essayées sur 24 images de nos athlètes 3D et des visages peints (`V43PhotoColorsTest`), jamais sur une vraie photo.
- Souplesse et mobilité : règles testées (`V42MobilityTest`), positions vues seulement en bâtons dessinés à partir du squelette 3D ; aucun kinésithérapeute ni entraîneur ne les a vérifiées. Muscles qui aident ou s'opposent : anatomie générale, relue par Claude seulement.
- Next Move et muscles 3D (PR 49) : règles testées (`V35NextMoveTest`), pages dessinées hors de l'application en 8 formats, 3D vu dans un navigateur avec les mêmes shaders et sur l'émulateur GitHub sans carte graphique ; jamais sur un vrai téléphone, vitesse sur le Redmi inconnue. Récupération, part de chaque muscle dans un exercice et « bonne semaine » sont des estimations. Textes des 102 muscles relus par Claude seulement, ni par un entraîneur ni par un kinésithérapeute.
- Amis (`Friends.kt`) : règles testées (`V36FriendsTest`) ; message échangé entre deux vrais téléphones jamais essayé. Signature : voir « Liens signés »
- Liens signés (`LinkSeal.kt`, PR 60) : règles testées (`V46SignedLinksTest`), et sur l'émulateur GitHub avec des liens signés hors de l'application ; jamais entre deux vrais téléphones, ni dans WhatsApp ou Telegram, qui pourraient couper un long message. Une signature dit quel téléphone a écrit, jamais si c'est vrai ; le premier téléphone vu est cru
- Clubs (`Clubs.kt`) : règles testées (`V39ClubsTest`) ; tableau jamais échangé entre de vrais téléphones. Sans serveur, un tableau ne change que quand quelqu'un envoie le message
- Grande salle derrière les pages (`Hall.kt`) : lisibilité vérifiée par `HallTest` ; jamais vue sur un vrai téléphone, temps de dessin sur le Redmi inconnu
- Carte d'un exploit (`AchievementCard.kt`) : règles testées (`V40AchievementsTest`), jamais partagée depuis un vrai téléphone
- Dossier d'athlète pour un sponsor (`ProjectScreen.kt`) et vidéo en direct d'un événement : règles testées (`V41AthleteFileTest`) ; PDF jamais ouvert sur un vrai téléphone, jamais montré à un vrai sponsor, texte sur les dons non relu par un juriste
- Sponsors d'un événement (`Sponsors.kt`) : règles testées (`V37SponsorsTest`) ; jamais essayé entre deux vrais téléphones ni avec un vrai sponsor.
- Accord de chaque athlète avant la caméra du juge, aussi dans un match : pages utilisées sur l'émulateur GitHub (29/12), règles testées (`V38CameraConsentTest`), jamais essayé avec de vraies personnes ; les mots ne sont pas relus par un juriste
- Doc Kairo (PR 51) : règles testées (`V36KairoTest`), pages dessinées hors de l'application en 7 formats ; sa chambre 3D vue seulement sur l'émulateur GitHub, jamais sur un vrai téléphone, vitesse inconnue ; sa voix jamais entendue. Ses mots relus par Claude seulement, ni par un entraîneur ni par un médecin.
- Compter par le rythme (PR 57) : vérifié sur les enregistrements de vraies personnes d'une base publique (poche : pompes 77 séries sur 84 justes à une près, sit-ups 51 sur 65 ; caméra : 538 sur 555), et sur toute la bibliothèque avec le corps de l'application seulement. Jamais sur un vrai téléphone. L'énergie est une estimation large.
- Matches (PR 58) : règles testées (`V38ArenaTest`), un match entier joué hors de l'application sur 4 formats, avec les QR codes dessinés puis relus par le même lecteur. Jamais lus par une vraie caméra ni entre deux vrais téléphones. Les valeurs des points sont un choix, aucun athlète ne les a essayées.
- Carte de licence : règles testées (`V38LicenceTest`), dessinée hors de l'application en 4 formats et relue par un lecteur de QR code, jamais sur un vrai téléphone ni avec une vraie photo.
- Niveaux et codes (PR 58) : règles testées (`V39PlansTest`), pages dessinées hors de l'application en 4 formats avec un vrai code ; le PDF et le partage : seulement sur l'émulateur GitHub. Aucune vraie vente, ni Google Play ni Paddle, n'a été essayée.
- Enregistrement et partage d'une vraie vidéo
- TalkBack lu à voix haute
- Une Gate jouée du début à la fin. Images des adversaires : jamais vues sur un vrai téléphone
- Événements personnels échangés entre deux vrais téléphones, ouverture de la carte et du groupe
- Reprise de l'inscription et de la vérification sur le Redmi
- Carte du monde : version finale vue sur l'émulateur du PC (25/12 : rues, position, parcs, 208 à 259 Mo) ; jamais vue sur un vrai téléphone. Groupes de parcs : vus seulement sur l'émulateur GitHub, qui ne dessine pas leur nombre
- « Near you » : qualité des résultats de Google Maps et du web selon la ville, collage d'un vrai lien Google Maps
- Corps 3D qui change avec l'âge, la taille et le poids : vu seulement dans Blender.
- Athlètes variés : vus avec Filament dans un navigateur (`tools/makehuman/looks/preview`), aussi dans 11 positions d'exercice, et dans l'application sur l'émulateur du PC (PR 27). PR 33 vue sur l'émulateur du PC et installée sur le Redmi (athlète visible en 2,4 s, 59 images par seconde). Les cheveux courts de la PR 35 : vus seulement dans le navigateur, vitesse sur le Redmi à mesurer. Temps de changement de vêtements sur le Redmi inconnu.
- Galerie et garde-robe : utilisées sur l'émulateur GitHub, sans athlète 3D à l'écran

- Musiques d'accueil et passeport à l'ouverture : passeport dessiné et regardé hors de l'application, musiques jamais écoutées par Claude, qui n'entend pas.
- Photo personnelle : vue sur l'émulateur du PC avec des images de nos athlètes 3D ; jamais essayée avec une vraie photo, ni le zoom à deux doigts
- Voix par niveau : relues par un logiciel de reconnaissance (phrases comprises), jamais écoutées par Claude
- « People » (PR 65) : règles testées (`V56RealBoardTest`), page dessinée hors de l'application en 3 formats ; jamais avec de vrais amis sur deux téléphones.
- « Worldwide » (PR 65) : règles de la base testées sur un Postgres à part (`server/supabase/test.sh`), signatures sur des codes écrits par le code de l'application (`functions/ranking/test.ts`), échanges avec un faux serveur seulement. Personne n'a encore rejoint le vrai serveur. Deux amis peuvent encore inventer des résultats ensemble ; les limites ralentissent, sans l'empêcher.
- Voix d'accueil : jamais entendue (sans test de niveau : code seulement, PR 65), ni essayée pendant de la musique, un appel ou avec un lecteur d'écran.
- Mouvements 3D des exercices : 14 vus dans l'application sur l'émulateur du PC (homme réaliste), les autres seulement en images de test. Femme, style Anime et autres corps : pas encore vus dans l'application.

- Animations de navigation (`Touch.kt`, `PageMotion.kt`, `GlideBar.kt`) : filmées seulement sur l'émulateur GitHub, sans athlète 3D. Fluidité sur le Redmi avec l'athlète 3D à mesurer.
- Tailles d'écran : vues en images dessinées hors de l'application (sans 3D, sans vraie caméra) ; vrais téléphones pliables, tablettes et téléphone couché jamais essayés. Caméra tournée en cours de test et nouveaux angles : jamais essayés avec une vraie personne.
- Séance sur l'écran verrouillé et widget : jamais vus sur un vrai téléphone. Xiaomi peut cacher la notification ou demander une autorisation de plus. Après la fin du repos, le compteur de la notification continue en négatif, car rien ne réveille l'application.
- Jours d'entraînement et première séance courte : règles testées (`V29TrainingDaysTest`, `V29QuickStartTest`), pages dessinées hors de l'application en 7 tailles, écrans utilisés seulement sur l'émulateur GitHub. Durée de la première séance (2 minutes) calculée, jamais chronométrée avec une vraie personne.
- Ménager une articulation (PR 46) : règles testées (`V30JointCareTest`), pages dessinées hors de l'application en 8 formats, écrans utilisés seulement sur l'émulateur GitHub. Le choix des mouvements doux vient de pages du NHS et de quelques études, relues par Claude : aucun kinésithérapeute ni entraîneur ne l'a vérifié.
- Pause : règles testées (`V26PauseTest`), écrans utilisés seulement sur l'émulateur GitHub
- Nouveaux mouvements (PR 31) : 5 vus dans l'application sur l'émulateur du PC (muscle-up aux anneaux, hefesto, L-sit, croix de fer, pull-over : justes), les autres seulement en images de test, aucun par un entraîneur
- Lâchers de barre et shoulder flag (PR 61) : redessinés d'après des descriptions écrites (`docs/MOVES_RESEARCH.md`), positions vues en bâtons et règles testées (`V48ReleaseMovesTest`) ; jamais vus par un athlète ni sur un téléphone
- Kairo après une série filmée dans un entraînement (PR 61) : règles testées (`V47SetWatchTest`), jamais avec une vraie personne
- Fluidité pendant un entraînement sur le Redmi : pas encore mesurée depuis la PR 27
- Matériel qui bouge avec l'athlète (PR 42, 52 mouvements) : vu seulement en images de test, jamais sur un téléphone ni par un entraîneur
- Choix du matériel et du lest, aussi dans les chemins et les entraînements spéciaux : règles testées, écran utilisé seulement sur l’émulateur GitHub

- Vente avec Paddle : règles testées avec un faux Paddle (`functions/code/test.ts`, `V39PlansTest`), achat joué dans un navigateur avec un faux Paddle en 1280 et 360 px, puis un achat d'essai réussi par ANWAR dans le « Sandbox » (31/12, ordinateur). Jamais avec de l'argent réel, un renouvellement, un remboursement ni un téléphone ; aucune application n'a encore reçu un code de la vraie clé
- Vente au Maroc : page utilisée dans un navigateur en 1280 et 360 px, outil essayé avec une clé d'essai sur Linux, jamais sur le PC Windows d'ANWAR ni avec un vrai virement ; conditions en français et en arabe relues par Claude seulement
- Site web (31/12) : pages regardées en 1280 et 360 px de large sur ordinateur seulement ; textes des conditions relus par Claude, jamais par un juriste

- « Help us improve » : page dessinée hors de l'application et utilisée sur l'émulateur GitHub, qui n'envoie rien ; jamais avec une vraie application d'e-mail
- Boutons + et − (signalé par ANWAR le 1/1/2027) : défaut reproduit puis réparé hors de l'application avec des images lentes ; à revoir sur le Redmi, taille, âge et poids

- Retour de l'athlète 3D sur Home (0.9.2) : réparation jamais vue marcher là où le défaut existait. GitHub n'a jamais montré ce défaut. **(ANWAR)** sur le Redmi : aller de Home à Train et revenir 5 fois, dire si l'athlète revient

**Défauts connus**
- Première apparition du 3D : 5,1 à 6,7 s sur l'émulateur du PC et 2,4 s sur le Redmi le 25/12, avant la PR 39. Son gain n'est mesuré que sur GitHub, sans carte graphique : 10 à 12 s à partir de la deuxième ouverture au lieu de 83 à 96 s, tour à tour sur la même machine. Premier athlète d'un nouvel utilisateur (PR 45) : 10 à 11 s après « Continue » ; avant, il n'était toujours pas là au bout de 5 minutes. Sur le Redmi le 26/12, de l'ouverture à l'athlète : 6,0 s puis 1,4 s avec la PR 47 (12 min après l'installation), 7,0 s puis 2,0 s avec la PR 48 (quelques secondes après, une seule mesure, téléphone encore occupé) ; la première ouverture après une mise à jour refait la préparation. ESF Open : 3,8 s à sa première ouverture. Le début de la mesure a changé avec la PR 39, donc ces temps ne se comparent pas aux 2,4 s du 25/12. **À refaire sur un téléphone reposé**, et le PC reste à mesurer, avec le blocage au lancement, que GitHub n'a jamais montré
- Image 3D restée noire une fois après un changement de page très rapide (émulateur du PC, 24/12), réparée en rouvrant l'application : cause inconnue
- Le premier passage au style Anime prend environ 5 s, et la couronne flotte au-dessus de la tête
- L'athlète 2D a les couleurs et la coupe du 3D, mais pas chaque vêtement (capuche, jupe, foulard)
- À l'arrière, un bandeau peut laisser passer quelques mèches de la coupe « Textured »

**Limites voulues**
- Rivaux simulés, données locales au téléphone (sauf « Worldwide », si l'athlète rejoint)
- Les Gates, enquêtes et défis changent chaque semaine selon la date, sans internet. Il y a 4 Gates et 6 enquêtes, ensuite elles reviennent.

## 5. Décisions à respecter

**Prises par ANWAR**
- Personnages, noms et textes **originaux** : on s'inspire des animes, on ne copie rien
- Rien qui s'achète ne donne d'avantage au classement. Pro prévu à 4,99 $/mois ou 29,99 $/an avec 7 jours d'essai.
- Publicité : seulement des vidéos facultatives, jamais pendant l'effort
- Marque « ESF World Records », jamais le nom Guinness dans l'application
- Android d'abord, iPhone plus tard
- L'athlète doit être réaliste et unique pour chacun
- L'âge, le poids et la taille changent le modèle 3D et les exercices (24/12)
- 24/12 : athlètes plus beaux et très variés, avec de vrais vêtements d'homme et de femme ; visages proches de l'image envoyée (réalistes)
- 24/12 : ce qui se vendra pour les événements est un « Event Organizer Pass » (créer des événements, inviter, classement privé). L'Elo mondial ne s'achète jamais. Gratuit tant que le paiement n'existe pas.
- 24/12 : ajouter tous les mouvements statiques, dynamiques et lestés, avec leur dessin, et tout le matériel du sport ; garder tout ce qui existe dans Skills. Les chaînes andrystrong1 et Bruno Žgela servent d'exemple pour les postures : on ne copie ni vidéo, ni image, ni texte.
- 24/12 : dans Train, l'athlète 3D exécute chaque exercice, « Next » passe au suivant.
- 24/12 : les athlètes 3D doivent ressembler aux démos Humanoit, Mesh2Hair et Handcraft (visages, cheveux, mains réalistes), autant que le Redmi le permet.
- 24/12 : la façon de compter se choisit une fois avant l'entraînement et vaut pour tous les exercices ; elle reste modifiable.
- 24/12 : une voix accueille l'athlète (ElevenLabs), des couleurs agréables qui s'adaptent.
- 25/12 : une carte du monde dans l'application, qui utilise la position (remplace le choix de ne jamais demander la position).
- 24/12 : pour parler, chaque événement a d'abord un lien WhatsApp, Telegram ou Discord. Le chat de l'application vient après le lancement gratuit.

- 25/12 : on voit comment se fait un exercice avant de le choisir ; accueil avec voix et musique propres à chaque niveau, et une identité comme un passeport. Puis : voix faites avec une autre solution qu'ElevenLabs ; photo personnelle possible sur le passeport et le profil ; carte du monde avec la position.
- 25/12 : **« le plus important c'est il doit adapter à tous les phones »**. Chaque nouvel écran doit tenir sur un petit téléphone avec un grand texte, un téléphone pliable, un téléphone couché et une tablette.
- 25/12, 16 h 32 : **les 5 onglets restent** (Home, Train, Compete, Skills, Hub), avec toutes leurs pages. ANWAR a vu la version simplifiée à 4 onglets et la trouve ennuyeuse : ne pas la reproposer.
- 26/12 : un mode d'entraînement libre où la caméra reconnaît et compte le mouvement, « Next » pour le suivant ; nom laissé à Claude : « Free Flow ». Ce qu'il rapportera, dans cet ordre : le téléphone juge des événements dans l'« Event Organizer Pass », puis l'historique et l'analyse de la forme dans ESF Pro. Compter reste gratuit.
- 26/12, 15 h 45 : la version payante doit donner envie. En Pro : analyse des muscles comme aux échecs, un compagnon qui vit dans l'application. Compter dans la poche pour tous les exercices. Matchs avec passeport scanné, juge avec une clé, points selon la difficulté, l'enchaînement et le repos. Ce qui doit être payant l'est.
- 29/12, 16 h 32 (UTC) : chaque note doit être expliquée avec le plus de détails possible (`RepWhy.kt`).
- 29/12 : chaque répétition reçoit une note, avec sa trajectoire et tous les angles, comme une empreinte du mouvement ; tout doit être unique à l'athlète.
- 25/12 : la navigation doit être amusante à utiliser, avec de belles animations. Les 10 outils React Native envoyés par ANWAR ne marchent pas avec Kotlin : on refait leurs idées en Compose.

- 29/12 : e-mail public choisi pour la politique et la page Google Play (il est dans `docs/PRIVACY_POLICY.md`) ; nom public : ESF Calisthenics.
- 31/12 : un vrai classement dans Compete : d'abord un tableau de vraies personnes sans serveur, les rivaux simulés clairement marqués. ANWAR a aussi ouvert un compte Supabase (gratuit) pour un classement mondial avec compte facultatif : clé secrète et mot de passe jamais dans Git ni dans le fil.
- 31/12 : un site web, publié chez un hébergeur gratuit.
- 1/1/2027 : vendre d'abord au Maroc seulement, par virement bancaire, sans finir la vérification de Paddle. Son RIB n'est jamais sur le site, dans Git ni dans un fil.
- 31/12 : les codes vendus se font tout seuls ; la clé qui les signe est un secret de Supabase.
- 31/12 : la voix d'accueil est active par défaut, après le test de niveau comme quand on le saute, sans gêner la fluidité.
- 30/12 : s'inspirer des animes pour améliorer l'application, sans faire de vidéos ; plusieurs agents peuvent travailler en même temps.

**Choix de Claude, qu'ANWAR peut changer**
- « Your saga » : les noms, les six idées, 10 XP par jour pour Ten Seconds et 150 XP pour un arc terminé, jamais d'Elo ; un jour manqué n'éteint rien ; la grande salle reste le fond par défaut
- L'athlète de la semaine est plein après 4 jours d'entraînement, pour ne pas pousser à s'entraîner tous les jours
- La photo reste sur le téléphone, hors de la sauvegarde Google ; la carte à partager garde le portrait dessiné
- Le passeport s'affiche à l'ouverture au plus toutes les 4 heures ; jamais l'âge, la taille ou le poids dessus
- Première version gratuite, sans Pro ni publicité ; ce que Pro ajouterait est inclus
- Un jour manqué donne une quête de retour deux fois plus petite, jamais une punition
- Une pause pour blessure ou maladie garde les deux séries sans limite de temps et sans gel, peut commencer jusqu'à 7 jours en arrière et n'ajoute jamais de jour à une série. L'application croit l'athlète : une série donne de l'XP, jamais d'Elo.
- Articulation sensible (choix du coordinateur et de Claude, 26/12) : un entraînement allégé donne de l'XP mais ne change pas l'Elo, ni en bien ni en mal ; tests, duels, records et circuits personnels ne changent pas ; conseil de voir un médecin après 2 semaines ; une seule touche pour commencer ou arrêter
- Jours d'entraînement : facultatifs ; un choix compte à partir du jour où il est fait ; un jour manqué se rattrape jusqu'à 6 jours après et rend le gel utilisé ; quête légère les jours de repos
- Première séance courte : niveau deviné (Intermediate au plus, « Unverified »), jamais compté comme un résultat de test ; de l'XP, jamais d'Elo. Le test de niveau reste proposé en premier
- Téléphone en poche : proposé pour les tractions, dips, squats et burpees, plus pour les pompes du test (la hanche ne tourne que de 10 à 20°, l'ancien compteur n'en sentait aucune). Une série sans signal n'est jamais « Measured » : recommencer, compter en touchant l'écran, ou dire 0
- Free Flow : une série commence à la deuxième répétition (à la première pour tractions, muscle-ups et pompes en équilibre), car s'asseoir ressemble à un squat ; une pause de plus de 9 s commence une nouvelle série ; XP selon la durée, jamais d'Elo
- Juge d'un événement : le téléphone compte, l'organisateur décide (« It counts », « Do it again », « No result ») ; le meilleur essai reste ; les athlètes n'ont pas besoin de l'application ; seul le téléphone de l'organisateur peut écrire « judged » ; aucun Elo
- Compter par le rythme : proposé après le comptage par touches, car il peut se tromper d'une répétition ; il compte sans juger ; « not sure » n'est jamais « Measured »
- Énergie : une fourchette, seulement si le poids est donné, jamais un objectif
- Forme : on compare les répétitions d'une même série, jamais deux entraînements, car le téléphone n'est jamais au même endroit 
- Note d'une répétition : part de 10 et ne perd des points que pour une faute vue ; ce que la caméra ne voit pas ne coûte rien et est nommé ; ni Elo, ni points de match, et le compte ne change jamais. Gratuite en direct ; toutes les notes et empreintes gardées sont dans l'historique (Pro). Barème : `docs/FREE_FLOW.md`
- Next Move : ce nom ; un muscle principal compte 1 série, un muscle qui aide 0,5 ; jamais de coup proposé pour un muscle encore fatigué ; 3 muscles choisis au plus ; « Play this line » donne de l'XP, jamais d'Elo. Gratuit : le corps 3D, les noms et la position de la semaine ; Pro : tout le reste (ouvert à tous tant que Pro n'est pas vendu)
- Liens signés : un ami ou un membre vu depuis un autre téléphone attend un « oui » de l'athlète ; un message non signé est accepté pour quelqu'un de nouveau, avec un avertissement, jamais pour quelqu'un déjà connu par sa clé ; un participant n'apporte que son propre résultat
- Matches : une approbation simple n'a pas besoin de raison, tout le reste oui ; jamais d'Elo ; juger sur son propre téléphone ne donne pas de tampon ; ce qui est payé ne change jamais un point. Règles : `docs/MATCHES.md`
- Carte de licence : les barres suivent le niveau, jamais un achat ; seul le recto se partage, car le code sert à entrer dans un match ; jamais l'âge, la taille ou le poids
- Angles : arrondis à 10°, seulement quand la caméra est bien de côté (tractions : de face), sinon rien et où poser le téléphone ; Kairo ne dit qu'une chose par série
- Le téléphone apprend mais ne corrige jamais un nombre tout seul : il prévient seulement
- Avatar depuis la photo : seulement deux couleurs, après un accord à chaque photo, comme première idée à corriger ; pas de copie du visage, car le téléphone ne peut pas le faire honnêtement
- Étirements : jamais comptés comme du travail pour un muscle, sans points de match, sans capteur ; séries de 30 à 60 s, plus courtes que ce que les chercheurs conseillent (3 × 120 s), pour qu'elles soient faites
- Niveaux : Pro pour l'athlète (Next Move, Doc Kairo, historique et forme), Ultra pour coachs et organisateurs (rapport PDF, outils d'organisateur, Official Record Attempt, qui était en Pro). « AI coach plans » retiré, car rien n'existait derrière. Entraînement, comptage, Elo et matchs restent gratuits. Un code ne peut pas être annulé avant sa date de fin
- Doc Kairo : ce nom, son caractère et son histoire ; des mots écrits à la main, sans serveur ni IA qui écrit, donc rien ne sort du téléphone ; jamais de remarque sur un corps, un poids ou une absence ; l'amitié vient des entraînements et ne s'achète pas ; douleur ou détresse : il renvoie vers de vraies personnes. Pro, ouvert à tous tant que Pro n'est pas vendu
- « Worldwide » : comptes sans e-mail (nouveau téléphone = nouveau compte), 16 ans ou plus, 5 exercices au plus par mois, 3 résultats par mois et par juge, juge inscrit depuis 7 jours
- Quêtes, Gates, chemins et circuits personnels donnent de l'XP mais **jamais d'Elo**, car on pourrait tricher
- Âge, taille et poids sont facultatifs, restent sur le téléphone et ne sont jamais sur la carte à partager. L'application ne montre pas d'IMC et ne juge pas.
- Sauts remplacés dès 60 ans ou IMC 30 (sauf niveau Advanced et plus), modifiable par l'utilisateur ; un circuit sans ses sauts vaut 50 Elo de moins
- Carte du monde : MapLibre et OpenFreeMap (gratuits, sans compte), parcs du monde entier dans l'application (`parks.bin`, données OpenStreetMap, `tools/parks/parks.py`), car les serveurs gratuits étaient saturés (504 et 429 le 25/12). Position approximative seulement, demandée quand on touche le bouton, jamais gardée. Les recherches de « Near you » s'ouvrent dans Google Maps ou le navigateur. Une liste dans l'application coûterait environ 32 $ pour 1 000 recherches après 5 000 gratuites par mois (Google Places, 24/12) ; le serveur public d'OpenStreetMap refuse les applications.
- Un nouvel athlète commence en réaliste, plus en anime ; ceux déjà créés gardent leur style
- Grande salle avec une horloge à l'heure réelle derrière toutes les pages (demande d'ANWAR du 28/12 : ambiance sombre et dramatique, originale) ; « Plain » dans les réglages l'enlève. Couleurs « Mystery » de 21 h à 5 h avec « With the day »
- Un foulard (hijab de sport) fait partie de la garde-robe
- Lest proposé seulement après 10 tractions ou 12 dips, à partir de 18 ans ; + 2,5 kg quand la série est complète. Le lest ne change pas l'Elo ; un circuit sans barre vaut 50 Elo de moins
- Chemins : un matériel manquant est remplacé par un mouvement proche et l'écran le dit ; pas de lest avant 18 ans. Les leviers comptent pareil à la barre et aux anneaux, les planches se font aussi au sol
- Rareté « Elite » (environ 2 % des athlètes, estimation) entre Iconic et Rare
- Le repos compte comme un bon entraînement : le profil « Obsession » ne récompense pas l'excès

**Règles de calcul** (source : `core/domain`)
- Elo de départ = 600 + 12 × score du test. K = 40 pendant 30 parties, puis 20, puis 10 à partir de 2400.
- Le test est fait avec le corps de l'athlète : on ne corrige que le poids pris ou perdu depuis (`BodyFit`). La forme du corps est dans `BodyShape`.
- Un circuit vaut 900, 1200, 1500 ou 1800 selon la catégorie, + 50 en Hybrid
- Passer du niveau L au suivant coûte 100 + 40 × (L − 1) XP

## 6. Comment travailler dans ce dépôt

### Architecture
`feature → domain → model` et `data → domain`. Le domaine ne contient aucun code Android.

| Module | Rôle |
|---|---|
| `app` | Navigation (`EsfApp.kt`), dépendances à la main (`AppContainer.kt`), Hub (`hub/`), achats et publicité (`money/`) |
| `core/model`, `core/domain`, `core/data` | Kotlin Multiplatform : données, toutes les règles, fichiers JSON |
| `server/supabase` | Classement mondial : règles de la base, fonction qui contrôle les signatures ; fonction `code` pour les codes vendus ; leurs tests |
| `site` | Site web, construit par `site/build.py` ; la vente s'allume avec `shop.json` ; la page vie privée vient de `docs/PRIVACY_POLICY.md` |
| `core/designsystem` | Thème, composants, athlète 2D, tests en direct |
| `core/avatar3d` | Athlète 3D (Filament, SceneView) |
| `feature/*` | assessment, home, training, ranking, skills, events, records |

- Une nouvelle règle va dans `core/domain/src/commonMain`, avec un test dans `src/jvmTest`. Pas de `java.*` dans `commonMain`.
- Les données sont des fichiers JSON sur le téléphone (`athlete.json`, `growth.json`, `rivals.json`, `session.json`, `draft.json`). Ne jamais garder une saisie seulement en mémoire : le Redmi ferme l'application en quelques secondes. Tout nouveau champ doit avoir une valeur par défaut, sinon les anciens profils ne se lisent plus. Chaque fichier a une copie `.bak` : pour l'effacer à la main dans un test, effacer aussi la copie, sinon elle revient.
- Les textes de l'application sont en anglais.

### Commandes
Java 17. Le Java 25 fourni avec Android Studio sur le PC est trop récent pour Gradle 8.14.3.
```bash
./gradlew :core:domain:jvmTest :core:data:jvmTest :core:designsystem:testDebugUnitTest   # tests
./gradlew :app:assembleDebug -PfreeEdition   # comme la première version publique
./gradlew :app:assembleDebug                 # avec la fausse boutique Pro
./gradlew :app:bundleRelease                 # fichier pour Google Play
./gradlew :app:assembleOpen                  # ESF Open jamais sur Google Play
./gradlew :app:assembleCodes                 # ESF Codes, pour essayer les codes du site ; jamais sur Google Play
```
Ouvrir un écran précis, en version debug :
```bash
adb shell am start -n com.esf.calisthenics/.MainActivity --es route hub_gates --ez plain_athletes true
```
`--ef timescale 10` accélère les chronomètres.

### Tests GitHub (`.github/workflows/android.yml`, environ 30 min)
1. Tests unitaires et construction
2. `smoke-test.sh` : lancement, captures, puis version finale jusqu'à la caméra
3. `walk.py features`, `walk.py features2` (la suite, car GitHub arrête un test après 60 min) et `walk.py looks` : chaque fonction utilisée comme une personne, puis les écrans sur tablette
4. `walk.py phones` (7 tailles d'écran) et `walk.py versions` (Android 8 et 16)
5. `athlete3d.py` : l'athlète 3D dessiné par la version finale, sans carte graphique. Dix ouvertures, changement de coupe, page quittée à tout moment, premier athlète d'un nouvel utilisateur. Temps à la fin du journal, images `athlete3d_*.png`. Sans les autres tests : « Run workflow » avec `only_3d`.

Images pour Google Play, avec l'athlète 3D : « Run workflow » avec `store` (`store-screens.py`), puis `tools/store/pictures.py`.

Les captures vont sur la branche `ci-screens`, dossier `runs/<commit>`. Cette branche pèse environ 3 Go : ne pas la télécharger en entier, lire un dossier avec `gh api`.

### Pièges déjà rencontrés
- **Animations** : une page se crée avec `page(...)` dans `EsfApp.kt`, pas `composable(...)`. Les pages glissent mais ne deviennent jamais transparentes, car l'athlète 3D est dessiné sur sa propre surface. Rien ne tourne sans fin, et `LocalReducedMotion` coupe tout. SceneView ne dessine que quand la page est à l'arrêt (`RESUMED`) : `Avatar3D.open` attend ce moment pour construire l'athlète. Les tests GitHub ont les animations coupées, sauf « Animations between the pages » qui les filme (`walk_moving.mp4`).
- **Onglets** : la navigation ne dit où elle est qu'après la première image, d'où `lastRoute` dans `EsfApp.kt` (sinon la barre arrive en retard et un appui tombe sur la carte derrière). L'onglet Home revient en arrière avec `popBackStack` : rouvert comme les autres, il montrait la dernière page ouverte depuis Home.
- **Téléphone en poche** (`PocketCounter`) : le capteur nourrit le compteur directement, car la page n'est plus dessinée quand l'écran est éteint. Squats : angle de la cuisse, qui tourne ; tractions et dips : hauteur calculée sur 1,3 s ; burpees : couché puis debout. Aucune série ne commence ni ne finit sur une faute avant la première bonne répétition. Régler les seuils seulement avec de vrais enregistrements : la base MM-Fit (téléphone dans la poche du pantalon) sert à vérifier, sa licence n'est pas claire, donc ne jamais la mettre dans Git. Méthode : `docs/POCKET_COUNTING.md`.
- **Free Flow** (`FreeFlow.kt`) : pas de modèle entraîné, des règles sur ce qui reste en place et ce qui bouge, en longueurs de corps. Après un changement, lancer `V32FreeFlowTest`. Régler seulement avec de vraies personnes. Méthode et chiffres : `docs/FREE_FLOW.md`.
- **Compter par le rythme** (`RhythmCounter`) : toute la série est relue chaque seconde, le nombre peut donc changer. Les mêmes seuils pour la poche et la caméra. Un nouvel exercice à répétitions : lancer `V37RhythmTest`, puis l'ajouter à `POCKET_RHYTHM` ou `UNSEEN` (`WorkoutCounting.kt`). Jamais dans la poche quand on se retourne ou lâche la barre. Un essai simulé ne prouve rien : les petites rotations y passaient et échouaient sur de vraies personnes.
- **Muscles 3D** (`MuscleGl`) : petit moteur OpenGL ES 3 à nous, pas Filament. Il ne dessine que si quelque chose change, sur son propre fil. Le corps plat (`MuscleMap`) attend dessous et reste si le téléphone ne peut pas. Après un changement du modèle : `tools/anatomy/README.md`, puis `V35MuscleMeshTest`. **Le crédit BodyParts3D doit rester dans l'application** (licence CC BY 4.0).
- **Clé des codes de déblocage** : la clé privée ne va jamais dans Git, sur GitHub ni dans un fil. Seule exception, acceptée par ANWAR le 31/12 : un secret de Supabase, pour les codes automatiques. Celle de la version debug ne sert qu'aux tests. Pour voir les niveaux en debug sans boutique : fichier `try_selling`, comme `plans` dans `walk.py`.
- **Adresses des fonctions Supabase** : `ranking` répond à `/functions/v1/quick-endpoint` et `code` à `/functions/v1/smooth-responder`. Supabase a choisi ces adresses à la création ; changer le nom ne les change pas. Ne pas les supprimer.
- **Codes signés** (`Seals`) : ne jamais écrire « vérifié » pour ce qu'une signature ne prouve pas. Tout nouveau champ va à la fin, sinon les anciens codes ne se lisent plus. Le scanner a besoin de 1280 × 960 : en 640 × 480 les grands codes sont trop fins.
- **Liens signés** (`LinkSeal`) : tout lien envoyé passe par `signed { }` et tout lien reçu par `readLink` (`hub/Links.kt`), jamais par `parse` directement. L'identifiant d'un événement est calculé avec ses règles et la clé de son organisateur (`madeId`) : un champ fixé au départ y entre, un champ que l'organisateur peut changer n'y entre pas. La clé ne quitte pas le téléphone : après une restauration sur un autre, les amis doivent dire « Yes, it's them » et un ancien événement ne peut plus être classé.
- **Doc Kairo** : `KairoSet` est la seule horloge d'une série : le corps, le dessin et le nombre la lisent. Ne jamais compter à part. Les mots : règles dans `docs/KAIRO.md`.
- **Chiffres de précision** : `CountProof` répète ceux de `docs/POCKET_COUNTING.md`. Changer les deux ensemble.
- **Nouvel exercice et muscles** : l'ajouter dans `MuscleWork.kt`, sinon `V35NextMoveTest` échoue.
- **Images peintes en code** (`YearArt`, `ArcArt`, `NotebookArt`, `InsideArt`, `MangaArt`, `Yard`) : peintes une fois, hors du fil principal, puis gardées. Jamais pendant une animation. Les pages reçoivent des valeurs simples ; `SagaScreens.kt` seul lit et enregistre.
- **Images des Gates** : faites par `tools/gates/bosses.py` avec les outils du film (dossier `film` du PC, hors du dépôt). Un adversaire de plus = une valeur de `Boss`, une image 1080 × 1080 dans `drawable-nodpi`, sa couleur et sa description dans `BossPicture.kt`. L'ordre des valeurs décide de la semaine : toujours ajouter à la fin.
- **Texte dans une petite boîte** : `LineText` rétrécit aussi quand la hauteur manque ; dans un rond de 30 dp, donner plutôt `cappedSp` et `lineHeight`.
- **Toutes les tailles** : jamais de hauteur fixe sur un bouton (`heightIn(min = …)`), `FlowRow` pour une rangée de choix, `shareOfHeight` pour une image, `LineText` pour un nombre ou un nom, `isNarrow()` pour mettre l'un sous l'autre (`Fit.kt`). Un texte de plus de 20 sp sur deux lignes a besoin de `lineHeight`.
- **Mouvements 3D** : `MoveMotion` part des dessins de `MoveGuides`. Après un changement, lancer `V21MoveMotionTest` : il vérifie les 4 squelettes. Un pli proche de 180° doit tourner autour de l'axe du genou ou du coude (`fold`), jamais par le chemin le plus court : la jambe se retourne. Il mesure aussi les pieds et mains qui glissent au sol (idée du guide Motion Studio envoyé par ANWAR le 24/12).
- **Nouvel exercice et articulations** : `JointCare` donne la liste des mouvements doux pour le poignet, le coude et l'épaule. Un mouvement absent de ces listes est remplacé quand l'articulation est sensible : l'ajouter s'il est vraiment doux.
- **Lâcher la barre** : `spin` dit de combien le corps a tourné à chaque position, `swapFrom` à partir de quand il est de l'autre côté. Un genou ne se plie que dans un sens : dans `Leg`, le tibia a toujours un angle plus petit que la cuisse, sinon la jambe fait le tour. Après un changement, `V48ReleaseMovesTest`.
- **Matériel qui bouge** : `MoveGear` place lest, anneaux, élastiques et cordes à chaque image. Le nombre de pièces ne doit jamais changer pendant un mouvement, car le 3D les crée une seule fois. `stage` dans `MoreMoveGuides` donne d'autres positions au 3D quand le dessin est vu de dessus.
- **Poids du corps** : un mouvement tenu par les mains seules est déplacé pour que son centre de masse soit sous la barre ou au-dessus des mains (`balance`, 0 pour les élans). `V21MoveMotionTest` le vérifie, avec la barre dans la main fermée. Regarder aussi la main de près en haut du mouvement, pas seulement en bas : c'est là qu'elle lâchait.
- **Mains en retard sur le corps** : après avoir posé les articulations dans `onFrame`, appeler `animator.updateBoneMatrices()`, sinon la peau suit avec une image de retard et les mains quittent la barre. Les tests du domaine ne le voient pas.
- **« Pressed » n'est pas le doigt** : sur une page lente, plusieurs touches rapides y ressemblent à un seul appui long. Une répétition suit le doigt (`RepeatIconButton`).
- **Écran de démarrage** : `provider.iconView` échoue quand Android l'affiche sans logo (application fermée en arrière-plan puis rouverte sans passer par l'icône). GitHub ne le voit pas, car les animations y sont coupées ; reproduit sur l'émulateur du PC.
- **Logo sans fin sur GitHub** (3 essais ratés, 24 et 25/12) : ce n'était pas l'application. `pm clear` retire la tâche avec un peu de retard et tuait le processus relancé aussitôt. `release-camera.py` attend maintenant 5 s.
- **Blocage au lancement** (« l'application ne répond pas », vu 1 fois sur 4 sur l'émulateur du PC, sur batterie, le 25/12) : SceneView attend sans limite le fil de Filament quand la surface 3D reçoit une taille ou disparaît. Ce fil était lent, pas bloqué. La surface n'est donc créée qu'une fois l'athlète chargé, et `QuickResize` limite l'attente suivante (PR 39). Jamais d'attente sans limite sur le fil principal.
- **File de Filament pleine** : SceneView renvoie tout le squelette à chaque image. Pendant qu'un shader se compile, la file est pleine en une seconde environ et l'application s'arrête jusqu'à la fin du shader (4 s vues sur GitHub). L'athlète reste donc immobile tant qu'on ne le voit pas (`HumanAthlete.still`). Ne rien envoyer à chaque image avant ce moment.
- **Tests GitHub et jour de la semaine** : « Training days » ne vérifie la semaine que du mardi au dimanche. Une carte ajoutée sur Home un lundi ne casse donc le test que le lendemain, pour toutes les branches.
- **Rien ne bouge pendant que le 3D charge** : chaque nouvelle image de la page prend du temps au calcul des shaders. L'athlète dessiné qui respirait en attendant retardait le 3D de 13 à 100 s sur GitHub, puis à 350 s une fois la file de Filament libérée. `AvatarView(like3D = true)` est donc immobile, et sur la page d'accueil les lumières et les poses attendent que l'athlète soit visible (`seen`). Pas d'animation sans fin à côté d'un athlète 3D qui charge.
- **Surface 3D et page immobile** : Android n'affiche une nouvelle surface qu'avec un dessin de la page. Sur Home, où rien ne bouge en attendant le 3D, `Avatar3DView` redemande donc un dessin de temps en temps jusqu'à ce que l'athlète soit visible.
- **Images sautées** : SceneView ne dessine pas une image quand la carte graphique est en retard, sans le dire. `WatchedRenderer` compte les vraies images ; ne jamais compter les appels de `onFrame`.
- **R8** retire ce que MediaPipe lit par réflexion : la caméra marchait en debug et pas en version finale. Toujours tester la version finale.
- **MediaPipe** : fermer le modèle pendant qu'il lit une image arrête toute l'application sans erreur Java. Le fermer sur le fil qui lit les images (`PoseCamera`).
- **L'émulateur de GitHub n'a pas de vraie carte graphique** : dans les tests 2 à 4, il meurt si l'écran dessine l'athlète. Y utiliser `home_no_athlete` et `plain_athletes`, aussi avec une `route` : Home est dessiné un instant derrière, avec son athlète. Pour voir le 3D sur GitHub, il faut `-gpu swangle` et lancer l'application avec `--ez software_3d true`, comme `athlete3d.py` : l'image est juste, mais très lente. La vitesse se mesure sur le PC ou un téléphone. `plain_athletes` et `software_3d` marchent aussi dans la version finale, mais seulement sur un émulateur.
- **Carte du monde sans noms de rues sur un émulateur** : défaut connu de MapLibre avec OpenFreeMap sur émulateur (maplibre-native, ticket 3648) ; un vrai Pixel 3 les affiche.
- **Installer sur le Redmi** : la question d'installation vient une fois pour chaque application (normale et ESF Open). ANWAR doit être devant le téléphone.
- **Recherche de ville** : le `Geocoder` d'Android manque sur certains téléphones et émulateurs. La liste `cities.bin` passe d'abord. Elle est faite par `tools/cities/cities.py`.
- **Fichiers `.gz` dans `assets`** : Android les renomme et les décompresse à la construction ; `parks.bin` est un gzip sous un autre nom exprès.
- **Cloud Claude** : au 24/12, Google Maven est inaccessible. Seuls les tests du domaine peuvent y tourner ; le reste se construit sur GitHub. Blender (`tools/makehuman`) y marche.
- **Émulateurs du PC** : `Pixel_6_Pro` contient le profil d'ANWAR, ne jamais l'effacer. Utiliser `ESF_Release_Test`. Les scripts de `.github/scripts` suppriment l'application et ses données : ils refusent un vrai téléphone, et si le Redmi est branché aussi, il faut choisir l'émulateur avec `ANDROID_SERIAL`.
- **Redmi** : il doit être déverrouillé, la question d'installation disparaît en 10 s environ. Passer à la version Google Play obligera à supprimer la copie de test, donc sa progression : prévenir ANWAR avant.

### Ne jamais mettre dans Git
`keystore.properties`, `*.jks`, `*.pem`, mots de passe, captures ou sauvegardes montrant le profil d'ANWAR.

### Documents
| Sujet | Fichier |
|---|---|
| Téléphone en poche | `docs/POCKET_COUNTING.md` |
| Free Flow, reconnaissance du mouvement | `docs/FREE_FLOW.md` |
| Matches : points, juge, codes signés | `docs/MATCHES.md` |
| Doc Kairo : caractère, règles de ses mots, sources | `docs/KAIRO.md` |
| Next Move, muscles : règles et sources | `docs/MUSCLES.md`, `tools/anatomy/README.md` |
| Publication | `docs/PLAY_LAUNCH_CHECKLIST.md`, `docs/RELEASE.md`, `docs/STORE_LISTING.md`, `docs/PRIVACY_POLICY.md`, `docs/DATA_SAFETY.md` |
| Argent et croissance | `docs/MONETIZATION.md`, `docs/GROWTH.md` |
| Histoire et design | `docs/STORY_IDEAS.md`, `docs/DESIGN_RESEARCH.md` |
| Licences des modèles 3D | `docs/ASSETS.md`, `tools/makehuman/README.md` |
| Mouvements : sources et règles | `docs/MOVES_RESEARCH.md` |
| Futur | `docs/ROADMAP.md`, `docs/IOS_PLAN.md`, `docs/AI_PLAN.md` |

## 7. Tenir ce fichier à jour

Dans **chaque PR** qui change l'application ou l'avancement :
1. Changer la date et l'état en haut, puis la partie 1.
2. Cocher ce qui est fini dans la partie 2. Quand une étape est entièrement finie, la retirer et ajouter une ligne à l'historique.
3. Noter dans la partie 4 ce qui n'a pas été testé. Ne jamais écrire « testé » sans l'avoir vu marcher, et dire où : GitHub, PC ou téléphone.
4. Noter toute décision d'ANWAR dans la partie 5.
5. Garder le détail technique dans `CHANGELOG.md` et `docs/`, pas ici.
