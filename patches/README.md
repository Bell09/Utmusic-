# YTM Home Feed patches

`YouTubeMusicModels.kt` and `YouTubeMusicClient.kt` are already updated on main.

`UsicViewModel.kt` and `InnerTubeParser.kt` were briefly overwritten; restore from commit `4151bb2` then apply:

```bash
git checkout 4151bb288704b8e7a9acf130d1e8605d2f2bbb2e -- \
  app/src/main/java/com/usic/player/viewmodel/UsicViewModel.kt \
  app/src/main/java/com/usic/player/data/ytm/InnerTubeParser.kt

# Then replace those two files with the full versions from the conversation artifacts,
# or re-apply the logic described in the PR discussion.
```

Full fixed sources were prepared locally. Preferred: restore the two files from history, then re-run the agent or manually merge the home-feed wiring (ytmHome state, loadMusicFeed branch, parseHomeFeed shelves).
