# The environment of the screenshot tests, locally as well as on CI (./gradlew :shared:screenshotTest).
# Its fonts and libraries determine how text renders, so the golden images are only valid for this image. Changing it,
# e.g. by updating the base image, may require recording them again.
FROM eclipse-temurin:25-jdk@sha256:a3004be8af9de358fb952d3535a3c3475d16d32430b9dff29f91a6fb8f9c8677

# libgl1: Skia, which Compose renders with, links against OpenGL even when rendering offscreen.
# fonts-dejavu-core: the only font, so that the text always renders with the same one.
RUN apt-get update \
    && DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends \
        git fontconfig fonts-dejavu-core libgl1 libx11-6 libxext6 libxrender1 libxtst6 libxi6 \
    && rm -rf /var/lib/apt/lists/*

# Tells the Gradle build that it runs in this container, see build-logic/.../ScreenshotTestsConventionPlugin.kt.
ENV RECIPEPLAN_SCREENSHOT_CONTAINER=true
