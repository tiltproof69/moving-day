# One leaving chest at (x, -60, z), filled with a kit. Arguments: x, z, block, kit.
$setblock $(x) -60 $(z) $(block)
$function movingday_showcase:kit/$(kit) {x:$(x),z:$(z)}
