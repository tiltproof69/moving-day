# testmod

A tiny "leaving" mod per Minecraft version and loader, used only by dev runs and GameTests (never shipped).
Layout: `testmod/<mc>/{common,<loader>}/src/main/...`, compiled as the `testmod` source set of each `mc/<mc>/<loader>` project.

Contents (SPEC §7.1): container block, machine block with a non-extractable slot, block that drops its contents on removal,
shared-handler multiblock, item with data, tagged block.
