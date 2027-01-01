#!/bin/sh
# Baut die Samsung-Datei aus dem Ordner app. Signiert wird sie erst bei der Installation.
cd "$(dirname "$0")/app" && rm -f ../StreamView-Samsung.wgt && zip -q -9 ../StreamView-Samsung.wgt config.xml index.html app.js regular.ttf bold.ttf icon.png
