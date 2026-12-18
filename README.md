# The Other

A Minecraft **Forge 1.20.1** mod about a dark oak door that is also a threshold.

- **Minecraft:** 1.20.1
- **Loader:** Forge 47.4.28
- **Java:** 17
- **Build:** ModDevGradle Legacy 2.0.148, Gradle 8.14.5
- **Mod id:** `the_other`
- **Package:** `io.github.williamsisaacmann.theother`

## What it does

- Placing a **dark oak door** marks it as special. The mark is persisted in the
  world's saved data and survives restarts.
- **Right-clicking** a marked door to open it plays the end portal sound.
- The open doorway becomes a **one-sided window** into **The Other**, a dark void
  dimension: from the front of the door you see the darkness beyond, from the back
  the doorway is just see-through.
- **Walking through** the doorway moves you between the door and its paired door on a
  small platform in the void, with **no loading screen**. The first crossing creates
  the return door and platform.
- Walking off the platform in the void drops you back at the door you came through.

The window currently draws the void's darkness (the destination is an empty, dark
world). The renderer is deliberately isolated so a full destination-scene renderer can
replace it later.

## Build (GitHub Actions only)

This project is built online only:

1. Push to `main`.
2. Open **Actions -> Build** in the GitHub repository.
3. Download the `the-other-jar` artifact from the green run.
4. Install the jar in a Forge 1.20.1 instance.

## Repository layout

```text
The-Other-Door/
├── build.gradle                   ModDevGradle Legacy setup
├── gradle.properties              mod + loader metadata
├── src/main/java/io/github/williamsisaacmann/theother/
│   ├── TheOther.java              entry point
│   ├── TheOtherDimensions.java    dimension keys
│   ├── TheOtherNetworking.java    SimpleChannel registration
│   ├── common/                    door registry, events, travel
│   ├── network/                   door mark sync packet
│   └── client/                    one-sided window renderer, screen suppression
├── src/main/resources/data/the_other/
│   ├── dimension/the_other.json       void dimension
│   └── dimension_type/the_other.json  dark dimension type
└── .github/workflows/build.yml     the only place it compiles
```
