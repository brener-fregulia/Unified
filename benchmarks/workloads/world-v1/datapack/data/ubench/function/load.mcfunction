# world-v1: tick counter #t (-1 until the player has joined).
scoreboard objectives add ubench dummy
execute unless score #t ubench matches -2147483648..2147483647 run scoreboard players set #t ubench -1
