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
- The open doorway shows a **window into The Other**, an alternate world: the view is
  painted with a correct horizon, receding ground bands and a sky gradient (drawn from
  both sides of the door for now).
- **Walking through** the doorway moves you between the door and its paired door on a
  small platform in The Other, with **no loading screen**. The first crossing creates
  the return door and platform.
- The Other is a superflat world for now (bedrock, dirt, grass under a plains sky).

The window is an analytic flat-world view, not a true second-world render; the
renderer is deliberately isolated so a full destination-scene renderer can replace it
later.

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
│   └── client/                    door window renderer, screen suppression
├── src/main/resources/data/the_other/
│   ├── dimension/the_other.json       void dimension
│   └── dimension_type/the_other.json  dark dimension type
└── .github/workflows/build.yml     the only place it compiles
```
