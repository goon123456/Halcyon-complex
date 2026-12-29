-- Every opening between rooms, in one place: Kit.Room cuts these out of any wall they touch.
-- (axis, x, floor y, z, width, height)
return function(Kit)
	local P = Kit.Portal
	-- Sector 1: Quarters
	P("z", 0, 0, 0, 10, 10) -- arrival > main hall
	P("z", 0, 0, -60, 12, 11) -- main hall > atrium
	P("x", 8, 0, -33, 8, 9) -- main hall > dorm corridor
	P("z", 26, 0, -26, 5, 8) -- dorm 1
	P("z", 48, 0, -26, 5, 8) -- dorm 2
	P("x", 60, 0, -33, 6, 8) -- SECRET nursery
	P("x", -8, 0, -28, 5, 8) -- washroom
	P("z", -43, 0, -40, 5, 6) -- washroom > vent
	P("z", -43, 0, -80, 5, 6) -- vent > cafeteria
	P("x", -36, 0, -105, 10, 9) -- atrium > cafeteria
	P("x", -70, 0, -112, 6, 8) -- cafeteria > kitchen
	P("z", -92, 0, -130, 5, 8) -- kitchen > freezer
	P("x", -84, 0, -140, 5, 8) -- SECRET hideout
	P("x", 36, 0, -100, 10, 10) -- atrium > generators
	P("x", 80, 0, -112, 6, 8) -- generators > pump room
	P("z", 0, 0, -130, 10, 10) -- atrium > decontamination
	-- Sector 2: Research
	P("z", 0, 0, -165, 10, 10)
	P("x", 10, 0, -190, 10, 10) -- specimen lab
	P("x", -10, 0, -190, 8, 9) -- containment
	P("x", -10, 0, -242, 8, 9) -- library
	P("x", -70, 0, -250, 6, 8) -- SECRET study
	P("x", 10, 0, -242, 8, 9) -- medbay
	P("x", 55, 0, -250, 5, 8) -- SECRET listening room
	P("z", 0, 0, -265, 8, 9) -- security
	P("z", 0, 0, -300, 10, 10) -- stair hall
	P("z", 0, 0, -330, 12, 10) -- stairs top
	-- Sector 3: Works
	P("z", 0, -40, -400, 12, 10) -- stairs bottom > junction
	P("z", -22, -40, -400, 6, 8) -- shelter
	P("x", -32, -40, -426, 10, 10) -- flooded tunnel
	P("x", -112, -40, -426, 10, 9) -- valve room
	P("z", -78, -48, -412, 6, 6) -- SECRET shrine, underwater
	P("x", 32, -40, -426, 10, 10) -- turbine hall
	P("z", 0, -40, -450, 14, 12) -- reactor
	P("x", 50, -40, -505, 8, 9) -- pipe maze
	P("x", -50, -40, -510, 6, 8) -- SECRET vault
	P("z", 0, -40, -560, 12, 10) -- deep gate
	P("z", 0, -90, -640, 12, 11) -- stairs > caves
end
