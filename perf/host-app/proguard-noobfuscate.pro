# INVESTIGATION ONLY (-PctperfReadableNames): keep real class and method names so profiles and
# method traces are readable. Shrinking and inlining stay ON, so the code paths match a release
# build. Never used for measured numbers (renaming changes code size slightly).
-dontobfuscate
