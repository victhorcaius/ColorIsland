# ColorIsland

ColorIsland is a modified version (a fork) of **Smart Island**, © 2026 Animesh Gupta
(github.com/agupta07505/SmartIsland), changed in December 2026. Like the original it is licensed under the GNU General Public License v3, see `LICENSE`.

The notice at the top of each source file is the original one and has to stay. Files that are new in ColorIsland say so.

What was changed: new name, package, icon and screens. This is the edition without root: the app pairs with the wireless debugging
of its own phone and has a small helper of its own started through it, which grants the permissions, makes room in the status bar and
keeps pop-ups away; for Android 11 and later. The edition for root is on the branch `main`; what it can do more (an LSPosed module that
reports unlocks and turns the island of ColorOS off) is not in this one. Since 1.1 the island
itself (`island/`), its window, its settings and the unlock animation are written anew after the ColorOS one; what is left of
the original is mostly the reading of notifications and media. Removed: the original's updates (1.3 has its own, for this
fork, and only on request), support and community pages, idle widgets, the app launcher, notification history, timers of its own, Shizuku, bundled fonts.
