# Contributing

Fixes to a movement, a player or the documentation are welcome. For anything bigger, open an issue first.

## Report a movement

Open an issue with the name of the exercise, the body (male or female), the frame number from the player, and what is wrong. A screenshot helps.

## Change the player

If you change how a clip is read, change [docs/FORMAT.md](docs/FORMAT.md) too.

- `./gradlew :player:testDebugUnitTest` must pass.
- Look at a few exercises yourself: `barbell-bench-press` has a bar and a bench, `alternating-hammer-curl` two dumbbells, `machine-leg-press` a machine with moving parts, `backstroke-swim` water.

## Add an exercise

The movements are code, see [motions/README.md](motions/README.md). Add a line to a file in `motions/sets`, build it, and send the new files in `data` too. Do not copy movements from videos, animations or motion capture that you may not share.
