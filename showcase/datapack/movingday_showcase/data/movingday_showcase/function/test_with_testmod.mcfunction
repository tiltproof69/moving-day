# The same build with Moving Day's dev testmod instead of Expanded Storage (used to test this datapack).
function movingday_showcase:setup
function movingday_showcase:room {new_storage:"minecraft:barrel"}
function movingday_showcase:chest {x:2,z:7,block:"movingday_testmod:test_chest",kit:"ingots"}
function movingday_showcase:chest {x:3,z:7,block:"movingday_testmod:test_chest",kit:"building"}
function movingday_showcase:chest {x:4,z:7,block:"movingday_testmod:test_chest",kit:"farm"}
function movingday_showcase:chest {x:5,z:7,block:"movingday_testmod:test_chest",kit:"tools"}
function movingday_showcase:chest {x:6,z:7,block:"movingday_testmod:test_chest",kit:"mob"}
function movingday_showcase:chest {x:7,z:7,block:"movingday_testmod:test_chest",kit:"building"}
function movingday_showcase:chest {x:8,z:7,block:"movingday_testmod:test_chest",kit:"ingots"}
function movingday_showcase:chest {x:2,z:4,block:"movingday_testmod:test_chest",kit:"farm"}
function movingday_showcase:chest {x:8,z:4,block:"movingday_testmod:test_chest",kit:"mob"}
function movingday_showcase:player {leaving_a:"movingday_testmod:gadget",leaving_b:"movingday_testmod:old_ingot"}
tellraw @s {"text":"Moving Day showcase (testmod) built.","color":"green"}
