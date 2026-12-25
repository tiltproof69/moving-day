function movingday_showcase:setup
function movingday_showcase:room {new_storage:"sophisticatedstorage:barrel"}
function movingday_showcase:chest {x:2,z:7,block:"ironchest:iron_chest",kit:"ingots"}
function movingday_showcase:chest {x:3,z:7,block:"ironchest:gold_chest",kit:"building"}
function movingday_showcase:chest {x:4,z:7,block:"ironchest:iron_chest",kit:"farm"}
function movingday_showcase:chest {x:5,z:7,block:"ironchest:diamond_chest",kit:"tools"}
function movingday_showcase:chest {x:6,z:7,block:"ironchest:iron_chest",kit:"mob"}
function movingday_showcase:chest {x:7,z:7,block:"ironchest:gold_chest",kit:"building"}
function movingday_showcase:chest {x:8,z:7,block:"ironchest:diamond_chest",kit:"ingots"}
function movingday_showcase:chest {x:2,z:4,block:"ironchest:gold_chest",kit:"farm"}
function movingday_showcase:chest {x:8,z:4,block:"ironchest:diamond_chest",kit:"mob"}
function movingday_showcase:player {leaving_a:"ironchest:iron_chest",leaving_b:"ironchest:diamond_chest"}
tellraw @s {"text":"Moving Day showcase built. Next: /movingday scan me","color":"green"}
