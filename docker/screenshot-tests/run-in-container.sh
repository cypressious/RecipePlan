#!/usr/bin/env bash
# Runs the screenshot tests in the container. The :shared:screenshotTest task starts it, see
# build-logic/.../ScreenshotTestsConventionPlugin.kt.
#
# /src is the repository, mounted read-only. The build runs in a copy in /work, so that its output doesn't mix with
# the host's. The golden images and the failures directory are mounted into /work, so that recorded images and
# comparison images end up on the host. The arguments are passed to Gradle, e.g. -PrecordScreenshots.
set -euo pipefail

goldens=shared/src/jvmTest/screenshots

# Copy what git doesn't ignore, so that build output, local settings and credentials stay out of the container.
# The golden images are already mounted.
git config --global --add safe.directory /src
cd /src
git ls-files --cached --others --exclude-standard -z \
    | grep --null-data --invert-match "^$goldens/" \
    | tar --null --ignore-failed-read --files-from=- --create --file=- \
    | tar --directory=/work --extract --file=-

cd /work
# A checkout on Windows may have CRLF line endings.
sed -i 's/\r$//' gradlew
chmod +x gradlew
# /work is new for every run, so storing the configuration cache would be wasted work.
./gradlew --no-daemon --console=plain -Dorg.gradle.configuration-cache.read-only=true :shared:screenshotTest "$@"
