# The Other

A Minecraft **Forge 1.20.1** mod about a dark oak door that is also a threshold.

- **Minecraft:** 1.20.1
- **Loader:** Forge 47.4.28
- **Java:** 17
- **Build:** ModDevGradle Legacy 2.0.148, Gradle 8.14.5
- **Mod id:** `the_other`
- **Package:** `io.github.williamsisaacmann.theother`
- **Required at runtime:** Immersive Portals (Forge) 3.0.7+ and Cloth Config 11.1+

## What it does

- Placing a **dark oak door** marks it as special. The mark is persisted in the
  world's saved data and survives restarts.
- **Right-clicking** a marked door to open it plays the end portal sound.
- Opening a marked door creates a real see-through portal through **Immersive Portals**:
  the doorway renders the actual world on the other side (both directions, both faces),
  using IP's four-entity bi-way bi-faced portal cluster - the same pattern IP uses for
  nether portals.
- **Walking through** the doorway moves you between the door and its paired open door on
  a small platform in The Other, seamlessly, with **no loading screen** (IP teleports you
  without a vanilla dimension-change screen). The first opening creates the paired door
  and platform.
- The Other is a superflat world for now (bedrock, dirt, grass under a plains sky).
- Closing a door removes its portal cluster again; the pair is remembered in saved data.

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
