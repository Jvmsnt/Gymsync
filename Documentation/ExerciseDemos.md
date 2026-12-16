# Exercise demonstrations

Select an exercise in Workouts Hub → Exercise Library or Workout Coach. Only the selection loads a GIF. Pause, replay or expand the movement. Reduced motion starts it paused. The front and back maps show primary muscles in dark red and secondary muscles in light red, with text labels for both.

The 32 seeded exercises have 31 loops and one still for the forearm plank. The treadmill guide shows the walking variant. The maps are schematic. Camera angles, equipment models and illustration detail vary. Have a trainer review the guides before using them for instruction.

![Push-Up guide in the Exercise Library](exercise-guide.png)

## Sources and reuse

The [catalog](../frontend/src/lib/exercises.json) records individual source links, credits, edits and muscle assignments. The same credits are available under **Media credits** in the player.

- **13 videos by Goulart via [wger](https://wger.de/api/v2/video/)**. The trimmed, reframed, resized grayscale GIFs are shared under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/), like the originals. Prefer wger for future additions when the exact movement, equipment and per-video license match.
- **Exercise data & images: RepDB (https://repdb.co)**. Rowing Machine from the [free preview pack](https://repdb.co/exercise-animations/) was resized and converted from MP4 to GIF under [CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/). **Before commercial use, replace the rowing clip or obtain appropriate rights.** Check redistribution terms separately before committing any paid media to GitHub.
- **GymSync** created 18 illustrated guides including the still and all front/back muscle maps.
- The GIF decoder and binary parser carry an [MIT notice](../frontend/public/demos/decoder-license.txt).

## Updating a guide

1. Compare the movement, stance, equipment and muscle targets with the seeded instructions. Check permission to redistribute the adapted file in Git and app releases.
2. Add an opaque, full-frame GIF to `frontend/public/demos`. Keep width × height × frame count at or below 8 million. Add the file, credit, license, source URL and targets to the catalog.
3. Match the exact name, equipment and muscle group. This prevents a reused database ID from picking up another movement. Unmatched entries keep their recorded group and notes. If a file fails, its assigned map and notes remain available.
4. Run the frontend checks and [web verification](../.cursor/skills/verify-gymsync/features/demos.md). Review the source and rebuilt `frontend/dist` in the same PR. Installed copies receive changes with an app update. Playback needs no external API, credentials or local upload.
