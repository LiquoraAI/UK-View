export PATH=/opt/homebrew/opt/openjdk@17/bin:$PATH
set -e
B=buildtools
mkdir -p out/lib out/app
deps="$(ls $B/*.jar |grep -vE '/(android|r8|aapt|sig)\.jar$')"
