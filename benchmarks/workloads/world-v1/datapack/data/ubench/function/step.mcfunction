# world-v1 timeline in server ticks after the player joined (docs/benchmarks/methodology.md §4).
# @CAMERA_Y@ is the fixture's origin surface height + 20, filled in when the template is built.
scoreboard players add #t ubench 1
# warm-up 1..299 and static 300..700: fixed pose over existing terrain.
execute if score #t ubench matches 1..700 run tp @a 0.5 @CAMERA_Y@ 0.5 -45 25
execute if score #t ubench matches 300 run tellraw @a "ubench begin static"
execute if score #t ubench matches 700 run tellraw @a "ubench end static"
# rotate 701..1100: 3 degrees of yaw per tick at the same position.
execute if score #t ubench matches 701 run tp @a 0.5 @CAMERA_Y@ 0.5 -45 25
execute if score #t ubench matches 701 run tellraw @a "ubench begin rotate"
execute if score #t ubench matches 702..1100 as @a at @s run tp @s 0.5 @CAMERA_Y@ 0.5 ~3 25
execute if score #t ubench matches 1100 run tellraw @a "ubench end rotate"
# path 1101..1500: 0.2 blocks per tick east over existing chunks.
execute if score #t ubench matches 1101 run tp @a -40.5 @CAMERA_Y@ 0.5 -90 15
execute if score #t ubench matches 1101 run tellraw @a "ubench begin path"
execute if score #t ubench matches 1102..1500 as @a at @s run tp @s ~0.2 ~ ~ -90 15
execute if score #t ubench matches 1500 run tellraw @a "ubench end path"
# entities 1501..1900: 144 still pigs in view; measured from 1520.
execute if score #t ubench matches 1501 run tp @a 0.5 @CAMERA_Y@ 0.5 -45 25
execute if score #t ubench matches 1501 run function ubench:summon
execute if score #t ubench matches 1502..1900 run tp @a 0.5 @CAMERA_Y@ 0.5 -45 25
execute if score #t ubench matches 1520 run tellraw @a "ubench begin entities"
execute if score #t ubench matches 1900 run tellraw @a "ubench end entities"
execute if score #t ubench matches 1901 run kill @e[tag=ubench]
# newchunks 1901..2300: far from the generated square, 0.8 blocks per tick east: generation and first render.
execute if score #t ubench matches 1901 run tp @a 3000.5 160 0.5 -90 20
execute if score #t ubench matches 1901 run tellraw @a "ubench begin newchunks"
execute if score #t ubench matches 1902..2300 as @a at @s run tp @s ~0.8 160 ~ -90 20
execute if score #t ubench matches 2300 run tellraw @a "ubench end newchunks"
execute if score #t ubench matches 2320 run tellraw @a "ubench done"
