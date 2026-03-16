# Le Jeu des Des de Mozart

## Table des matieres

1. [Objectif du projet](#1-objectif-du-projet)
2. [Architecture generale](#2-architecture-generale)
3. [Modele de donnees musicales](#3-modele-de-donnees-musicales)
4. [Description des acteurs](#4-description-des-acteurs)
5. [Cycle d'execution d'une mesure](#5-cycle-dexecution-dune-mesure)
6. [Regle de selection des mesures](#6-regle-de-selection-des-mesures)
7. [Point d'entree](#7-point-dentree)
8. [Dependances et execution](#8-dependances-et-execution)
9. [Limites connues et pistes d'amelioration](#9-limites-connues-et-pistes-damelioration)
10. [Checklist avant rendu](#10-checklist-avant-rendu)

---

## 1. Objectif du projet

Ce projet reproduit le principe du jeu de des de Mozart avec des acteurs Akka.
Le programme genere un menuet de 16 mesures en continu :
- 8 mesures de premiere partie,
- puis 8 mesures de seconde partie,
- puis reprise au debut.

Chaque mesure est choisie aleatoirement a partir d'un lancer de 2 des (somme de 2 a 12).
La mesure choisie est ensuite jouee en MIDI.

---

## 2. Architecture generale

Le systeme contient 4 acteurs principaux :
- `ConductorActor` : orchestre la boucle de jeu, lance les des et cadence les tours.
- `ProviderActor` : convertit somme des des + position courante en index de mesure.
- `DataBaseActor` : stocke les 176 mesures et renvoie la mesure demandee.
- `PlayerActor` : transforme la mesure en evenements MIDI et les joue.

Flux logique :
1. Conductor lance les des.
2. Conductor demande une mesure a Provider.
3. Provider calcule l'index et interroge DataBase.
4. DataBase renvoie la mesure a Provider.
5. Provider transfere la mesure au Conductor.
6. Conductor envoie la mesure au Player.
7. Conductor programme le tour suivant apres 1800 ms.

---

## 3. Modele de donnees musicales

Le modele est base sur trois types :

```scala
abstract class ObjetMusical

case class Note(pitch: Int, dur: Int, vol: Int) extends ObjetMusical
case class Chord(date: Int, notes: List[Note]) extends ObjetMusical
case class Measure(chords: List[Chord]) extends ObjetMusical
```

Interpretation :
- `Note` : hauteur MIDI (`pitch`), duree (`dur` en ms), velocite (`vol`).
- `Chord` : instant de depart dans la mesure (`date`) + notes simultanees.
- `Measure` : liste ordonnee d'accords.

Exemple de lecture :
- `Chord(0, ...)` demarre au debut de la mesure.
- une note avec `dur = 600` dure 0,6 seconde.

---

## 4. Description des acteurs

### 4.1 DataBaseActor

Role : source de verite pour les mesures musicales.

Message recu :
- `GetMeasure(num)`

Reponse :
- `Measure` correspondant a `num`.

Stockage :
- `measures1` : 88 mesures (partie 1)
- `measures2` : 88 mesures (partie 2)
- `measures` : concat des deux listes (176 au total)

### 4.2 ProviderActor

Role : convertir la demande musicale abstraite (position + des) en index concret de mesure.

Etat interne :
- `position` entre 0 et 15 (avance a chaque demande)
- reference du demandeur pour renvoyer la mesure

Messages :
- recoit `ProviderActor.GetMeasure(diceSum)`
- recoit ensuite `Measure` de DataBase et la reexpedie

Point important : la formule de calcul garantit le passage de la partie 1 a la partie 2 apres 8 mesures.

### 4.3 ConductorActor

Role : boucle principale du jeu.

Messages :
- `StartGame()` : lance un tour
- `Measure` : mesure prete a jouer

Comportement :
- tire les des (2d6)
- demande la mesure au Provider
- transmet la mesure au Player
- planifie `StartGame()` dans 1800 ms

### 4.4 PlayerActor

Role : lecture MIDI.

Messages :
- `Measure(l)`
- `MidiNote(p, v, d, at)`

Comportement :
- decompose les accords en notes elementaires
- planifie `note_on` a `at`
- planifie `note_off` a `at + d`

Le syntheseur attendu est `Gervill` via `javax.sound.midi`.

---

## 5. Cycle d'execution d'une mesure

Sequence resumee :

```text
StartGame
  -> lancer des
  -> Provider.GetMeasure(diceSum)
  -> DataBase.GetMeasure(index)
  -> Measure retour
  -> Player joue la mesure
  -> scheduleOnce(1800 ms) -> StartGame
```

Ce mecanisme est non bloquant : le scheduler Akka gere le delai sans bloquer un thread avec une boucle active.

---

## 6. Regle de selection des mesures

Le menuet est compose de 16 positions (`p` de 0 a 15) :
- positions 0-7 : tableau 1
- positions 8-15 : tableau 2

Pour un lancer `d` entre 2 et 12 :

```text
col  = p mod 8
row  = d - 2
part = p div 8
index = part * 88 + row * 8 + col
```

Exemple :
- `p = 5`, `d = 9`
- `col = 5`, `row = 7`, `part = 0`
- `index = 61`

La mesure jouee est `measures(61)`.

---

## 7. Point d'entree

Le point d'entree cree les acteurs dans l'ordre des dependances puis envoie le premier message de demarrage :

```scala
object Concert extends App {
  val system = ActorSystem("MozartSystem")

  val database  = system.actorOf(Props[DataBaseActor],                        "database")
  val player    = system.actorOf(Props[PlayerActor],                          "player")
  val provider  = system.actorOf(Props(new ProviderActor(database)),          "provider")
  val conductor = system.actorOf(Props(new ConductorActor(provider, player)), "conductor")

  conductor ! ConductorActor.StartGame()
}
```

---

## 8. Dependances et execution

Configuration SBT :

```scala
scalaVersion := "2.11.12"

libraryDependencies += "com.typesafe.akka" %% "akka-actor"  % "2.5.18"
libraryDependencies += "com.typesafe.akka" %% "akka-remote" % "2.5.18"
```

Lancement :

```bash
sbt run
```

Pre-requis audio :
- JVM avec support `javax.sound.midi`
- syntheseur `Gervill` disponible

---

## 9. Limites connues et pistes d'amelioration

Limites actuelles :
- Pas de gestion d'erreur si un index invalide est demande.
- Pas d'arret propre du systeme (boucle infinie volontaire).
- Sortie console minimale, peu exploitable pour debug long.

Ameliorations possibles :
- Ajouter une validation d'index dans DataBaseActor.
- Ajouter un message `StopGame` pour terminer proprement.
- Ajouter un mode verbeux avec logs sur position, index et durees.
- Parametrer la duree de mesure via `application.conf`.

---

## 10. Checklist avant rendu

- Le projet compile et se lance avec `sbt run`.
- Le lancer de des apparait regulierement dans la console.
- Le son est joue sans coupure majeure.
- Le cycle de 16 positions tourne correctement (retour a 0 apres 15).
- Le programme reste stable plusieurs minutes.
