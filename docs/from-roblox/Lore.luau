-- The hidden story. Each note is found by touching a part tagged "LoreNote"
-- whose "NoteId" attribute matches an Id below. Finding all of them unlocks the secret form.
local Lore = {}

Lore.Notes = {
	{
		Id = "orientation",
		Title = "Orientation Memo",
		Body = "Welcome to Halcyon Annex. You have been cleared to work near Specimen L, a self-organizing polymer recovered from four kilometres beneath the ice. Staff call it Lacquer.\n\nDo not touch it. Do not speak near the open tank. Yes, the second rule is real.",
	},
	{
		Id = "day12",
		Title = "Lab Log, Day 12",
		Body = "Lacquer ignores light, heat and music. It does not ignore voices.\n\nToday I played a recording of my daughter laughing, and the whole sample climbed the glass toward the speaker. It is not hunting. I think it is listening.\n\n— Dr. I. Vasko",
	},
	{
		Id = "incident7",
		Title = "Incident Report #7",
		Body = "Technician O. Brand made skin contact during a seal failure.\n\nHe is alive. He is also six feet of glossy black canine who still asks everyone how their weekend was. Designation: Inkhound.\n\nBrand has asked that we stop using the word \"specimen\".",
	},
	{
		Id = "torn",
		Title = "Torn Page",
		Body = "Every one of them says the same thing when you ask what it was like.\n\n\"It doesn't hurt. It's quiet in here.\"\n\nThey are not attacking us. They are trying to bring us with them. I don't know if that is better or worse.",
	},
	{
		Id = "order31",
		Title = "Director's Order 31",
		Body = "Effective immediately, the Annex is sealed. Containment proceeds with the purge protocol at 0600.\n\nDr. Vasko's objection is noted and denied. Dr. Vasko's access card has been revoked.\n\n(Scrawled underneath: You cannot purge people. — I.V.)",
	},
	{
		Id = "final",
		Title = "Final Recording",
		Body = "I'm going into the core tank before 0600. If Lacquer wants a voice so badly, it can have mine, and I will teach it to ask first.\n\nIf anyone finds this: I am not gone. Listen for me near the light.",
	},
}

Lore.SecretUnlockText = "The light answers. Something in the core remembers your voice.\nPrism form unlocked."

Lore.ById = {}
for index, note in Lore.Notes do
	note.Index = index
	Lore.ById[note.Id] = note
end

return Lore
