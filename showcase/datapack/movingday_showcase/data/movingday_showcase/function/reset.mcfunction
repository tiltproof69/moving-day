# Clears the showcase area (x 0..10, z 0..8, from the floor up to y -30) and restores the superflat grass.
# Moving Day's crates are barrels in this area, so this also removes them: only reset when you want to film again.
fill 0 -60 0 10 -30 8 minecraft:air
fill 0 -61 0 10 -61 8 minecraft:grass_block
kill @e[type=minecraft:item,x=0,y=-61,z=0,dx=10,dy=31,dz=8]
