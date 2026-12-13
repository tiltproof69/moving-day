# The filmed player's own things: leaving items loose in the inventory, inside a shulker box with mixed items,
# and in the ender chest. Arguments: leaving_a, leaving_b (item ids from the leaving mod).
clear @s
$give @s $(leaving_a) 4
$give @s $(leaving_b) 2
give @s minecraft:diamond_sword[enchantments={levels:{"minecraft:sharpness":4}}] 1
give @s minecraft:cooked_beef 48
give @s minecraft:torch 64
$give @s minecraft:shulker_box[custom_name='"Mixed stuff"',container=[{slot:0,item:{id:"$(leaving_a)",count:3}},{slot:1,item:{id:"minecraft:oak_log",count:64}},{slot:2,item:{id:"minecraft:cobblestone",count:64}},{slot:3,item:{id:"$(leaving_b)",count:1}},{slot:4,item:{id:"minecraft:iron_ingot",count:30}},{slot:5,item:{id:"minecraft:bread",count:16}}]] 1
$item replace entity @s enderchest.0 with $(leaving_a) 2
item replace entity @s enderchest.1 with minecraft:emerald 20
