# Handoff: fewer CI failures from Maven Central rate limits

**Delete this file before merging this branch.** It only describes the unfinished work on
`claude/gradle-retries-1797679603870`.

## Why

The Build run for `1438aab` on `main` failed in `build-android-debug`: Maven Central answered
`429 Too Many Requests` for `org.jetbrains.compose.ui:ui-tooling:1.13.0`. Re-running the job succeeded. Two causes:

- Gradle retries 429s, but by default only 3 attempts, waiting 1 s and 2 s.
- setup-java's `cache: gradle` keeps one cache entry for all jobs, saved by whichever job finishes first. It
  didn't hold the Android job's dependencies, so that job downloaded them on every run.

## Done

- `67ba418`: `gradle.properties` sets `org.gradle.internal.network.retry.max.attempts=6` and `initial.backOff=2000`
  (waits 2, 4, 8, 16 and 32 s). Gradle reads these internal properties as system properties; a later Gradle version
  could rename them.
- `dcd4d94`: the Gradle jobs in `build.yml` use `gradle/actions/setup-gradle@v6.5.0` for caching instead of
  setup-java's `cache: gradle`. Its default "enhanced" provider keys the cache per job and is free for public repos.
  `cache-provider: basic` would not help: it uses setup-java's shared key. Pull request runs only read the cache.
- AGENTS.md notes both.
- `zizmor --offline .github/workflows` reports no findings. The online audits need GitHub access, so CI's `zizmor` job
  is the real check.

## To do

1. Regenerate the actions lockfile, which couldn't be done from the cloud session (it had no GitHub API access to
   `gradle/actions`). Until then, `verify-actions-lock` fails.

   ```
   gh extension install github/gh-actions-lock   # if not installed yet
   gh actions-lock
   ```

   Commit `.github/workflows/actions.lock`. Don't edit it by hand.
2. Open a pull request and check its run: all jobs pass, including `zizmor` and `verify-actions-lock`, and the
   "Set up Gradle" steps work.
3. Delete this file, then merge.
4. After the merge, check that later runs on `main` restore the Gradle cache in each job and that
   `build-android-debug` no longer downloads its dependencies.

## Not covered

The screenshot tests build in a Docker container with its own Gradle home, so they still download from Maven Central
on every run. Only the longer retries help there.
