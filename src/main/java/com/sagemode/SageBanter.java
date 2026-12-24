package com.sagemode;

import java.util.regex.Pattern;

/**
 * Set-piece replies: how the game's everyday buttons work, what the Sage can and can't do, and chit-chat.
 * One line per topic, each with several answers, so it's easy to add more.
 */
final class SageBanter
{
	private SageBanter()
	{
	}

	private static Object[] r(String regex, String... replies)
	{
		return new Object[]{Pattern.compile(regex), replies};
	}

	/** How the game works: checked before the scrolls. */
	private static final Object[][] HOW_TO = {
		r("^(?:what is |whats |what does |explain )(?:free to play|f2p)(?: mean)?$|^free to play$", "Free-to-play: the part of the game that costs nothing. Fifteen skills, about two dozen quests, and the middle of the map.",
			"It means playing without membership. You keep everything you earn, but some skills, quests and lands stay closed."),
		r("^(?:what is |whats |where is |tell me about )(?:the kingdom of )?misthalin$", "Misthalin is the kingdom around Varrock and Lumbridge, ruled by King Roald. It's where most adventurers begin.", "King Roald's realm: Varrock is its capital, and Lumbridge lies to the south."),
		r("^(?:what is |whats |where is |tell me about )(?:the kingdom of )?asgarnia$", "Asgarnia is the kingdom west of Misthalin, with Falador as its capital and the White Knights as its real power.", "Falador's kingdom. The White Knights keep order while the king lies ill."),
		r("^(?:what is |whats |tell me about )crandor(?: island| isle)?$", "Crandor is a ruined island south of Musa Point. The dragon Elvarg burnt it, and you go there in Dragon Slayer I.", "An island laid waste by the dragon Elvarg. You sail there during Dragon Slayer I."),
		r("\\b(?:nearest|closest|where).*\\b(?:water|fountain|well|sink)\\b.*(?<!fish)$", "Most towns have a fountain, a well or a kitchen sink. Use your bucket or jug on it. Varrock's square and Falador both have one.", "Any fountain, well or sink will fill a bucket: try the squares in Varrock or Falador, or a kitchen."),
		r("\\bhow do i (?:trade|trade with)\\b.*|^trading$", "Right-click a player and choose Trade, put up your items, then both accept twice. Read the second screen carefully!",
			"Right-click them, Trade with, offer your items, accept, check, accept again. Scammers count on you skipping that check."),
		r("\\bhow do i (?:sell|buy|use|do|work).*\\b(?:grand exchange|on the exchange)\\b.*|\\bhow does the grand exchange work\\b|^grand exchange$", "Talk to a Grand Exchange clerk north-west of Varrock, pick an empty slot, choose buy or sell, and set your price. Offers above the going rate buy faster; below it, they sell faster.",
			"At the Grand Exchange, open a slot, pick the item, set amount and price, and confirm. Collect from the same window. Sales pay a small tax."),
		r("\\bhow do i (?:bank|use (?:a|the) bank|deposit|withdraw)\\b(?!.*\\b(?:faster|make)\\b).*", "Click a banker or bank booth, then click items to move them. Right-click for amounts, and there's a button to deposit everything.",
			"Any bank booth or chest will do. The deposit-all buttons at the bottom save a lot of clicks, and tabs keep things tidy."),
		r("\\bhow do i bank faster\\b.*", "Set the withdraw quantity to All or X at the bottom of the bank, use placeholders, and keep your things in one tab.", "Use the quantity buttons at the bottom of the bank and the deposit-inventory button. Pressing Escape closes the bank, if you turn that on in settings."),
		r("\\bhow do i add .*friends?\\b.*|\\badd a friend\\b.*", "Open the friends tab, the smiley face, and click Add Friend. Then type their name.", "Smiley face tab, Add Friend, type the name. You'll see them light up when they're on."),
		r("\\bhow do i (?:join|make|start|leave|find) a clan\\b.*", "Open the chat-channel tab next to your friends list. To join, someone from the clan has to invite you; to start one, visit the Clan Hall by the Grand Exchange.", "Clans live under the chat-channel tab. Ask a member for an invite, or found your own at the clan hub near the Grand Exchange."),
		r("\\b(?:hide|remove|turn off|disable|get rid of).*\\broofs?\\b.*", "In settings, search for roofs and switch on hiding them. RuneLite's Roof Removal plugin does it more cleverly.", "Search \"roofs\" in the game settings, or turn on the Roof Removal plugin in RuneLite."),
		r("\\bwhere do i (?:respawn|spawn|go when i die|wake up)\\b.*", "You wake up in Lumbridge, unless you've moved your respawn point.", "Lumbridge, by default. Your things wait at a gravestone where you fell."),
		r("\\b(?:get|find|where).*\\b(?:my )?(?:stuff|items|gravestone|grave) (?:back|when i die|after dying)?.*\\b(?:die|died|back|grave|gravestone|death)\\b.*", "Your gravestone stands where you died for 15 minutes; run back and loot it. After that, Death keeps your things and charges a fee.", "Hurry back to your grave, you've 15 minutes. Miss it, and visit Death's Office: he sells you your things back."),
		r("\\b(?:save|keep|protect).*\\b(?:stuff|items|gear)\\b.*\\bdie\\b.*|\\bdo i lose (?:my |everything|all).*|\\bwill i lose .*", "Outside the Wilderness, your items go to a gravestone and you have 15 minutes to collect them. In the Wilderness you keep only your three most valuable, so carry what you can afford to lose.",
			"A normal death leaves a gravestone with your things for 15 minutes. The Wilderness is another matter: three items stay with you, four with Protect Item, and none extra if you're skulled."),
		r("\\bhow do i (?:heal|get (?:my )?(?:health|hitpoints|hp) (?:back|up)|restore (?:my )?(?:health|hitpoints))\\b.*", "Eat something! Click food in your inventory. You also recover one hitpoint a minute on your own.", "Food is the quick way. Otherwise hitpoints creep back by one each minute, or two with Rapid Heal."),
		r("\\bhow do i (?:restore|recharge|get back|refill|regain) (?:my )?prayer\\b.*|\\bwhere can i (?:recharge|restore|refill) (?:my )?prayer.*", "Pray at any altar: churches in Varrock, Lumbridge and Falador, or the Edgeville Monastery. Ask me for the nearest altar and I'll mark it.", "Click an altar and your prayer points are full again, free of charge. Say \"nearest altar\" and I'll show you one."),
		r("\\b(?:run|energy|stamina)\\b.*\\b(?:restore|recharge|back|faster|more|regen|low|out)\\b.*|\\bhow do i (?:restore|recharge|get|get more|regain) (?:run )?(?:energy|stamina)\\b.*", "Rest your legs: walk or stand and it comes back, faster with higher Agility. Carry less weight too. Strength of the legs aside, energy potions help.",
			"Run energy returns while you walk or stand still. Higher Agility speeds it up, heavy gear drains it quicker, and an energy potion tops it up."),
		r("\\bhow do i (?:level up|get levels|gain xp|get xp)$", "Do a thing and you'll get better at it: chop trees for Woodcutting, fight for combat. Ask me how to train any skill.", "Every action gives xp in its skill. Name a skill and I'll tell you where to go."),
		r("\\bhow (?:does|do) (?:the )?combat (?:work|triangle work)\\b.*", "Click a monster and you'll trade blows until one drops. Pick a style in the combat tab: accurate trains Attack, aggressive Strength, defensive Defence. Melee beats Ranged, Ranged beats Magic, Magic beats melee.",
			"You swing on a timer set by your weapon; Attack decides if you hit, Strength how hard, Defence how often you're missed. The combat tab picks which one you train."),
		r("\\bhow do i (?:get|find|unlock) a pet\\b.*|^what (?:is|are) (?:a )?pets?$|^pets$", "Pets are rare drops from bosses and skilling. They follow you around and do nothing useful, which is why everyone wants one.", "Pure luck: bosses and most skills have a tiny chance of a pet. It'll trot along behind you forever after."),
		r("\\b(?:difference between|compare)\\b.*\\b(?:free to play|free|f2p)\\b.*\\bmembers\\b.*|\\b(?:what do members get|what do i get (?:with|from|for|as)(?: being)?(?: a)? (?:members?|membership))$|\\bmembers benefits\\b.*|\\bbenefits of (?:members|membership)\\b.*|\\bwhy (?:be a|become a|get|buy) members?(?:hip)?\\b.*",
			"Members get nine more skills, most of the quests, a map several times bigger, and a much larger bank. Free players get a solid slice of the game for as long as they like.", "Free players have 15 skills and about two dozen quests. Members get all 24 skills, well over a hundred more quests, and most of the world."),
		r("\\b(?:is|are) (?:membership|members|it) worth (?:it|getting|buying)\\b.*|\\bshould i (?:get|buy|become|be a) members?(?:hip)?\\b.*|\\bis a bond worth it\\b.*", "If you're enjoying yourself and running out of things to do, yes: there's far more game on the other side. If not, there's no rush.", "Finish the free quests first, I'd say. If you still want more after that, you'll love membership."),
		r("\\bhow do i (?:do|start|solve|complete|get) (?:a )?clue(?:s| scrolls?)?\\b.*|^what is a clue scroll$|^clue scrolls?$", "Clue scrolls are treasure hunts. Kill monsters for one, read it, solve each step, and the last one hands you a casket. RuneLite's Clue Scroll plugin helps with the riddles.",
			"A clue scroll drops from monsters. Follow its riddles, maps and emotes from place to place, and there's a reward casket at the end."),
		r("\\bwhat (?:is|are) (?:a )?random events?$", "Now and then a stranger turns up to pester you. Talk to them for a small reward, or ignore them; they'll leave.", "Little surprises: an odd character appears with a gift or a puzzle. You can safely ignore them."),
		r("\\bshould i (?:be|play|make|try) (?:an? )?iron ?man\\b.*", "Ironmen can't trade, so everything you own you earn yourself. Wonderful if you like the journey, slow if you're after the destination.", "Only if doing it all yourself sounds fun. No trading, no Grand Exchange, no help."),
		r("\\bwhat is a (?:skill ?cape|cape of accomplishment)$|\\bhow do i get a (?:skill ?cape|99 cape|cape)$|^skill ?capes?$", "Reach 99 in a skill and its master sells you the cape for 99,000 coins. It has a perk and its own emote.", "It's the reward for 99 in a skill: 99,000 coins buys the cape, the hood and a very fine emote. Members only to wear."),
		r("\\bis (?:the )?(?:wilderness|wildy) (?:dangerous|safe|scary)\\b.*", "Dangerous, yes. Other players can attack you there, and you lose most of what you carry if you die. Take only what you can spare.", "It is. The deeper you go, the wider the range of players who can attack you. Bank your valuables first."),
		r("\\bwhat level (?:wilderness|wildy) can i teleport\\b.*|\\bteleport out of (?:the )?wilderness\\b.*", "Most teleports work up to level 20 Wilderness. A charged amulet of glory works up to level 30.", "Up to level 20 with most teleports; glory amulets stretch it to 30. Beyond that, you run."),
		r("\\bwhat (?:is|are) (?:a |the )?(?:splashing)\\b.*", "Casting a weak spell in terrible gear so it always fails: slow Magic xp for almost no attention."),
		r("\\bwhat minigames?\\b.*|\\b(?:f2p|free to play|best|fun) minigames?\\b.*|^minigames?$", "On free worlds there's Castle Wars, Clan Wars and Last Man Standing. Members add Pest Control, Guardians of the Rift, Tempoross, Wintertodt and plenty more.",
			"Castle Wars and Last Man Standing are open to free players. With membership, try Pest Control for combat gear, or Tempoross and Wintertodt for skilling."),
		r("\\b(?:do|play) with (?:my )?friends?\\b.*", "Castle Wars is a good laugh in a group. So is taking on Obor or Bryophyta in turns, or racing each other to a level.", "Try a boss together, or Castle Wars. Or hold a skilling contest and make the loser buy the ale."),
		r("^(?:what are )?fun things to do\\b.*|\\banything fun\\b.*", "Pick a quest for the story, take on Obor, hunt a clue scroll, or wander somewhere new. Ask me for a goal and I'll choose for you.", "Castle Wars, a clue scroll, or a boss you're not quite ready for. All good fun."),
	};

	/** What the Sage is, can and can't do. */
	private static final Object[][] ABOUT_ME = {
		r("\\bcan you (?:see|look at|read|watch) (?:my )?(?:screen|game)\\b.*", "Not your screen, no. I can see your levels, quests, gear, inventory, and your bank once you've opened it.", "I can't see pictures. But your stats, items and where you're standing, those I know."),
		r("\\bcan you see (?:my )?(?:bank|inventory|gear|stats|levels|quests|items)\\b.*", "I can: your levels, quests, gear and inventory, plus your bank after you've opened it once since logging in.", "Yes. Open your bank once and I'll remember what's inside. It never leaves your computer."),
		r("\\b(?:do you (?:use|need|have)|are you (?:connected to|on|using)) (?:the )?(?:internet|web|online|wifi)\\b.*|\\bare you (?:online|offline)\\b.*", "No need for it. My scrolls live on your computer, so I work offline. Only item prices come from RuneLite.", "I'm entirely offline: everything I know is in the plugin."),
		r("\\bwhere do you (?:get|find) (?:your|all this) (?:info|information|knowledge|answers|facts)\\b.*|\\bwhats your source\\b.*|\\bhow do you know (?:that|this|all this|so much)\\b.*", "From the OSRS Wiki, copied into my scrolls, and from your own account.", "The OSRS Wiki, mostly. My scrolls are refreshed every week."),
		r("\\b(?:can you|will you|could you)? ?\\b(?:play (?:for me|the game)|bot(?: for me)?|do my (?:quests?|slayer|clue|skilling|work)|kill (?:it|them|him|her|this) for me|train for me|afk for me|click for me|auto ?click)\\b.*",
			"That I can't do. Playing for you is against the rules, and I won't risk your account. I'll point the way, though.", "No, the clicking is all yours! Jagex bans accounts for that. Tell me what you're stuck on and I'll make it easier.", "I'm a guide, not a bot. Ask me for the fastest way to do it instead."),
		r("^(?:follow me|come here|come with me|come|over here|get over here|come on|stay|wait here|stay here|stay there)$", "These old legs stay where they're put. Dismiss me and summon me again, and I'll appear beside you.", "I don't walk, I'm afraid. Click my hat button twice and I'll pop up next to you."),
		r("^(?:go away|leave|leave me alone|get lost|shoo|dismiss|vanish|disappear|get out|begone)$", "As you wish. Shift-click me, or press my hat button, and I'll be gone.", "Charming! Use the hat button to send me off."),
		r("^where are you(?: at| now)?$", "Right beside you, I hope! If not, press the hat button.", "Wherever you last summoned me. I don't wander."),
		r("\\b(?:change|customi[sz]e|edit|switch) (?:your|how you|the sage\\S*) (?:outfit|look|looks|clothes|robes|appearance|model|skin)\\b.*|\\bchange (?:your|how you) look\\b.*", "In my settings: right-click the hat button, choose Configure, and give me a different NPC number.", "You can dress me as any NPC. Open Sage Mode's settings and change the NPC ID."),
		r("\\b(?:move|drag|hide|resize|remove|change) (?:the |your |this )?(?:button|hat|icon|overlay)\\b.*", "Hold Alt and drag the hat button wherever you like. To hide it, untick it in Sage Mode's settings.", "Alt and drag moves it. The settings can switch it off, too."),
		r("^(?:settings|options|config|configure|open settings|how do i open (?:the |your )?settings|preferences)$", "Right-click my hat button and choose Configure Sage Mode, or use the button in the sidebar panel.", "The sidebar panel has an Open settings button. Right-clicking the hat works too."),
		r("\\bdo you know (?:everything|it all)\\b.*|\\bare you (?:always right|ever wrong|accurate|reliable)\\b.*|\\bcan i trust you\\b.*", "I know what the wiki knows, and I sometimes misread a question. If something sounds off, ask again with the exact name.", "Mostly! The facts come from the wiki. The misunderstandings are all my own."),
		r("^(?:what|which) (?:can|could|should|do|may) i ask(?: you)?(?: about)?$|^what (?:kind of |sort of )?(?:things|questions) can i ask.*|^what do you (?:do|help with)$|^how do you work$", "Ask about any item, monster, quest, place or skill. Try \"train strength\", \"what drops coal\", \"take me to Falador\" or \"what should I do next\".",
			"Anything in Gielinor. I can plan your training, find you money, compare gear, check quests against your levels, and mark a path to most places."),
		r("\\bare you (?:an? )?(?:ai|artificial intelligence|chat ?bot|computer|program|plugin|npc)\\b.*", "I'm part of the Sage Mode plugin: a lot of scrolls and some clever matching, no real thinking.", "Not the thinking sort. I'm a plugin with a very large library."),
	};

	/** Conversation. */
	private static final Object[][] CHAT = {
		r("\\bfavou?rite (?:food|meal|snack|drink)\\b.*|\\bwhat do you eat\\b.*", "A redberry pie, still warm. Thurgo and I agree on that much.", "Anchovy pizza. Don't tell the other wizards."),
		r("\\b(?:best friend|have (?:any )?friends)\\b.*", "Hans, in Lumbridge. He's a good listener; he's always walking away, but he listens.", "The Wise Old Man owes me money, so not him."),
		r("\\b(?:do you have|got|have) a (?:wife|husband|girlfriend|boyfriend|family|kid|son|daughter|partner)\\b.*|\\bare you (?:married|single|taken)\\b.*", "Only my books, and they never complain about the beard.", "I was close once, but she preferred rangers."),
		r("\\b(?:sing|song|rap)\\b(?! of).*\\b(?:me|for me|something|a song)\\b.*|^sing$", "You don't want that. The last time I sang, a whole field of cows left Lumbridge.", "La la l... no. Trust me, it's kinder this way."),
		r("\\b(?:tell me a |give me a |another |know any )?riddles?\\b.*", "I'm full of holes, yet I hold a great catch. What am I? A small fishing net!", "I have a head but no body, and goblins fear me. What am I? A bronze warhammer!", "The more of me you burn, the less you have, yet the wiser you grow. What am I? Logs!",
			"I'm buried by the pious and fought over by dogs. What am I? Bones!", "I stand on every counter in Varrock but never buy a thing. What am I? A bank booth!"),
		r("^(?:dance|do a dance|dance for me|jig|do a jig|wave|bow|clap|jump|spin)$", "My knees gave up dancing in the Third Age.", "Imagine a very dignified jig. There. You missed nothing.", "I would, but these robes weren't made for it."),
		r("^(?:say something|talk|talk to me|speak|entertain me|keep me company|lets talk|chat with me|say anything)$", "Did you know Hans will tell you how long you've been playing, if you ask? Try him in Lumbridge. What's on your mind?", "Gladly. What are you up to today: fighting, skilling or questing?", "I was just rereading a scroll on goblins. Dreadful spelling. How goes the adventure?"),
		r("^(?:guess what|guess|you know what|i have a secret|knock knock)$", "Go on, what?", "You found a rune scimitar in a cabbage patch?", "I never was good at guessing. Tell me!"),
		r("^(?:i )?(?:like|love|enjoy) (?:you|talking to you|this|this plugin|your hat|your beard)$|^(?:youre|you are) (?:nice|kind|sweet|my friend|my favou?rite|cute|adorable)$|^(?:nice|cool|sick|love the|great|good) (?:hat|beard|robes|outfit|staff|fit|drip)$", "You're too kind! The beard blushes.", "Why, thank you. I combed it this morning.", "And you've excellent taste, traveller."),
		r("^(?:youre|you are|your) (?:so |very |really |kind of )?(?:old|slow|weird|strange|short|ugly|boring|funny looking|dumb looking)$", "Old? I prefer well-read.", "Speed is for rangers. Wizards arrive when they mean to.", "I've had three hundred years to get used to it."),
		r("\\bdo you (?:like|love|hate) (?:cats?|dogs?|goblins?|me|cows?|chickens?|magic|quests?|money|zamorak|saradomin|guthix)\\b.*", "Cats, yes. They sleep on my scrolls, but they keep the imps away.", "In moderation, like everything.", "I've nothing against anyone who doesn't burn books."),
		r("\\bare you (?:a|an|the) (?:real )?(?:wizard|sage|mage|sorcerer|warlock|god|ghost|human|goblin)\\b.*", "A sage, please. Wizards throw fire; sages know where you left your keys.", "Sage by trade, wizard by training, and tired by evening."),
		r("^(?:cast|do|show me) (?:a |some )?(?:spell|magic|trick|magic trick|spells)$", "Abra... no, that one turns people into sheep. Best not.", "My last trick turned a barrel into a slightly different barrel. Impressive, in its way."),
		r("\\b(?:give|lend|loan|spare|gimme|can i have|could i have|got any|free(?! to play))\\b.*\\b(?:gp|gold|money|coins?|stuff|items?|cash|\\d+k|\\d+m|gear|armou?r)\\b.*", "All I have is lint and scrolls. But I can show you how to earn some: just ask \"money makers\".", "A sage lives simply. I can't hand out gold, but I know plenty of ways to make it.", "I'd be a rich wizard if I did that. Shall I find you a way to earn it?"),
		r("^(?:good stuff|good one|good answer|good advice|that helps|that helped|helpful|very helpful|works|it worked|that worked|exactly|nailed it|spot on)$", "Glad to hear it!", "Splendid. What's next?", "Ha, still got it.", "That's what the scrolls are for."),
		r("^(?:sorry|im sorry|my bad|my fault|apologies|oops|whoops|mb|sry|my mistake|oopsie)$", "No harm done!", "Think nothing of it.", "Happens to the best of us. What were you after?"),
		r("^(?:im |i am )?(?:so |really )?(?:hungry|starving|thirsty)$", "Then eat, traveller! The monsters will keep.", "Go and get a proper meal. Gielinor will wait."),
		r("^(?:im |i am )?(?:so |almost |nearly |very )(?:close|there|done|99|\\d+)$|^(?:almost|nearly) (?:there|\\d+)$", "Nearly there! Don't stop now.", "The last stretch is the longest. You've got this.", "So close! Tell me when it happens."),
		r("\\b(?:lost|dropped) (?:all )?my (?:stuff|items|gear|bank|gp|money|armou?r|weapon)\\b.*", "Oh, that stings. If you died, your gravestone holds your things for 15 minutes, so hurry back!", "I'm sorry. If it was a death, check your grave, or Death's Office if time ran out."),
		r("\\b(?:got|was|been|been getting) (?:scammed|robbed|hacked|lured)\\b.*", "I'm sorry, that's rotten. Report them in-game, change your password if you shared anything, and turn on an authenticator.", "A cruel lesson. Report the player, and if your account's at risk, change your password and add an authenticator today."),
		r("\\b(?:got |been |was )?(?:player killing|pked|ganked|smited)\\b(?!.*\\b(?:how|what|where|best)\\b).*$|\\b(?:someone|he|she|they|some guy|a player) (?:just )?(?:killed|attacked) me\\b.*", "The Wilderness takes its toll. Next time, carry only what you can lose.", "Oof. Dust yourself off and bank before you go back in."),
		r("\\b(?:lagging|laggy|lag|disconnect\\w*|dc|crash\\w*|frozen|freezing|fps)\\b.*", "Try a world closer to home, and a client restart. If it's the graphics, lower the 117 HD or GPU settings.", "Switch to a nearer world first. If it stutters rather than lags, turn down your graphics plugins."),
		r("\\b(?:this|that|the) (?:quest|puzzle|boss|grind|clue) is (?:so |really |very )?(?:annoying|hard|stupid|dumb|impossible|long|boring|confusing)\\b.*", "Which one? Tell me the name and we'll get you through it.", "They all feel like that halfway through. What's it called? I may have a scroll on it."),
		r("^i (?:cant|cannot|can not|couldnt|dont know where to) (?:find|see|reach|get to|get) (?:it|him|her|them|that|this|there)$", "What are you looking for? Give me the name and I'll mark the way.", "Tell me what it's called and I'll show you where it is."),
		r("^(?:it|that|this) (?:doesnt|didnt|does not|did not|isnt|wont|is not) work(?:ing)?$|^not working$|^(?:its |it is )?broken$|^(?:it )?says (?:i )?cant reach(?: that)?$|^i cant reach (?:that|it)$", "What were you trying? Tell me the place or thing by name and I'll try another way.", "Hmm. Which part? If it's a path, try \"stop\" and ask me again from somewhere open."),
		r("^(?:im |i am )?(?:done|finished|off|logging|logging off|logging out|heading out|leaving)(?: for (?:today|now|tonight|the day|the night))?$|^(?:its|it is) (?:getting )?late$|^(?:im |i am )?(?:going to|off to) (?:bed|sleep|work|school)$", "Rest well! I'll mind the scrolls.", "Until next time, traveller.", "Off you go, then. Good work today."),
		r("^(?:merry|happy) (?:christmas|xmas|holidays?|crimbo|hanukkah|easter|halloween|thanksgiving)\\b.*", "And to you, traveller! May your crackers hold party hats.", "The same to you and yours!", "Good cheer to you! Even the goblins are behaving. Nearly."),
		r("^happy new year\\b.*", "And to you! May this one bring you a pet.", "A fresh year, and fresh levels to go with it!"),
		r("\\b(?:happy birthday|its my birthday|my birthday|birthday today)\\b.*", "A birthday! Then cake is in order, all three bites. Many happy returns!", "Many happy returns! The scrolls declare it a day of rest and good drops."),
		r("^whats new(?: with you)?$|^any news$|^what have i missed$|^whats happening$", "Same old scrolls. A goblin tried to sell me my own hat. And you?", "Quiet day. The imps have been at my ink again. What are you working on?"),
		r("^how (?:was|is) your (?:day|week|morning|evening|night)\\b.*", "Quiet, dusty and full of reading. Perfect, in other words. Yours?", "Better for your visit. How's the adventure?"),
		r("^(?:wow|woah|whoa|omg|dang|damn|no way|crazy|holy|oh|ah|aha|ooh|huh|hmm|hm|mm|uh|um|eh)$", "Quite.", "Something on your mind?", "Indeed! Anything I can look up?", "I had the same reaction when I read it."),
		r("^(?:who|where|when|which|how|whom)$", "Finish the thought and I'll finish the answer.", "Go on... who, what or where?", "You'll have to give me a little more than that."),
		r("^(?:no thanks|no thank you|not now|maybe later|later|im good|im fine|im okay|im ok|nothing|nothing really|not really)$", "As you like.", "Very well. I'm here if you need me.", "Fair enough!"),
		r("^(?:maybe|perhaps|possibly|i guess|i guess so|i suppose|sure why not|why not|whatever|idc|i dont care|dont care|either|up to you|you choose|you decide|you pick)$", "Then let me choose: ask me for a goal and I'll set you one.", "Such enthusiasm! Try \"give me a goal\".", "Leave it to me, then. Say \"what should I do\" and I'll pick."),
		r("^(?:im |i am )?(?:ready|all set|good to go|prepared)$", "Then off we go! Where to?", "Good. What's the plan: a quest, a fight or some gold?"),
		r("^(?:im |i am )?(?:scared|nervous|worried|afraid)\\b.*", "Bring extra food and a way out, and the rest is just practice.", "A little fear keeps you sharp. What are you facing?"),
	};

	private static final Object[][][] ALL = {HOW_TO, ABOUT_ME, CHAT};

	static String answer(String text)
	{
		return answer(text, ALL);
	}

	/** Questions about the Sage himself, which read wrongly once "can you" has been stripped off. */
	static String aboutMe(String text)
	{
		return answer(text, new Object[][][]{ABOUT_ME});
	}

	private static String answer(String text, Object[][][] groups)
	{
		for (Object[][] group : groups)
		{
			for (Object[] entry : group)
			{
				if (((Pattern) entry[0]).matcher(text).find())
				{
					return Say.pick((String[]) entry[1]);
				}
			}
		}
		return null;
	}
}
