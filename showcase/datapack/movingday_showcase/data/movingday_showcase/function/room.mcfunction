# The storage room (x 0..10, z 0..8): plank floor, three walls 4 high, open roof (daylight) and open to the
# north, where the camera stands. Two blocks of the replacement storage mod sit in the front corners.
fill 0 -61 0 10 -61 8 minecraft:spruce_planks
fill 0 -60 8 10 -57 8 minecraft:spruce_planks
fill 0 -60 1 0 -57 8 minecraft:spruce_planks
fill 10 -60 1 10 -57 8 minecraft:spruce_planks
fill 0 -60 0 0 -57 0 minecraft:stripped_spruce_log
fill 10 -60 0 10 -57 0 minecraft:stripped_spruce_log
fill 0 -56 8 10 -56 8 minecraft:spruce_slab
fill 5 -60 1 5 -60 5 minecraft:red_carpet
$setblock 1 -60 1 $(new_storage)
$setblock 9 -60 1 $(new_storage)
