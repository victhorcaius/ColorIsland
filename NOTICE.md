# ColorIsland

ColorIsland is a modified version (a fork) of **Smart Island**, © 2026 Animesh Gupta
(github.com/agupta07505/SmartIsland), changed in December 2026. Like the original it is licensed under the GNU General Public License v3, see `LICENSE`.

The notice at the top of each source file is the original one and has to stay. Files that are new in ColorIsland say so.

What was changed: new name, package, icon and screens; a setup that checks root, the LSPosed module and all permissions;
root through KernelSU's own call as well as `su`; an LSPosed module that turns the ColorOS island off, hides icons behind
the island, reports unlocks, passes notifications on and keeps the app running; only for ColorOS 15. Since 1.1 the island
itself (`island/`), its window, its settings and the unlock animation are written anew after the ColorOS one; what is left of
the original is mostly the reading of notifications and media. Removed: the original's updates (1.3 has its own, for this
fork, and only on request), support and community pages, idle widgets, the app launcher, notification history, timers of its own, Shizuku, bundled fonts.
