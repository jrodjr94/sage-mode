import itertools,random,json
B=[]
def add(cat,exp,qs):
    for q in (qs.strip().split('\n') if isinstance(qs,str) else qs):
        q=q.strip()
        if q: B.append((cat,exp,q))
TR=r'would bring the next|early|[Bb]est logs|Not bad for your|You.re level \d+|guide says|guide, at|guide \(you|: at level|for level|\bAt \d+ |you.re \d+|With \d+|at level \d+'
lv=dict(strength=49,attack=51,defence=50,ranged=38,prayer=49,magic=68,runecrafting=59,mining=53,smithing=57,fishing=58,cooking=37,firemaking=33,woodcutting=53,crafting=61)
frames="""help me train {s}
can you help me train {s}
i need help training {s}
i want to train {s}
i need to level {s}
train {s}
{s} training
{s} guide
{s} tips
how do i get my {s} up
best way to train {s}
fastest way to level {s}
where can i train {s}
where should i train {s}
how do i level up my {s}
what's the best {s} method
tips for training {s}
any advice for {s}
teach me how to train {s}
show me how to train {s}
i wanna get better at {s}
my {s} is low
my {s} sucks
raise my {s}
how can i improve my {s} level
good spots to train {s}
what should i do to train {s}
fastest {s} xp
best {s} xp
good {s} xp
afk {s}
how do i get 99 {s}
road to 70 {s}
help with {s}
i'm stuck on {s}
how do i gain {s} levels fast
yo whats a good way to grind {s}
where do i go to train {s}
how to train {s} f2p
{s} levels
get my {s} to 60
what do i do for {s}
bro help me level {s}
i hate training {s} whats the easiest way""".split('\n')
S=list(lv)
for i,f in enumerate(frames):
    for j in range(2): 
        s=['strength',S[(i*3+j*5)%len(S)]][j]
        B.append(('train:'+s,TR,f.replace('{s}',s)))
add('train',TR,"""help me train my range
train mage
best way to train str
how do i train melee
help me train combat
i want to train my combat stats
how do i get stronger
get stronger
how do i raise my combat level
where should i train at my level
where do i train
lvl up wc fast
how to train rc
help me level fm""")
add('money',r'gp|\dk|an hour',"""help me make money
i need money
i want to make money
i need gp
i need some gold
make money
money
money making
money making methods
moneymaking guide
how can i make gp
best f2p money making
quickest way to make money
how do i get rich
im poor
im broke help
how to earn gold fast
how do i make bank
teach me how to make money
whats good gp per hour
ways to make money f2p
i need cash for a bond
how do i make a mil
how do i get my first million
how do i afford a bond
earn a bond
good money skills
how do i make money at my level
whats profitable
whats the best gp/hr for me
passive money
afk money making
make money with fishing
make money mining
can i make money cooking""")
add('kill',r'level \d+',"""help me find something to kill
what can i kill
i want to kill something
suggest a monster
recommend me a monster to fight
who should i fight
i want to fight something
what monster should i fight
find me a monster
whats a good monster for my level
best monsters for xp
best combat xp for me
what should i be fighting
what should i farm
what should i grind
what mobs should i kill
i wanna fight
something to kill
good mobs for me
whats easy to kill""")
add('kill boss',r'level \d+|Obor|Bryophyta',"""what boss should i fight
what bosses can i kill
f2p bosses
which boss is easiest
bosses for my level
i want to do a boss""")
add('quests',r'(?i)quest|difficulty|doable',"""help me find a quest
what quests should i do
what quest should i do
give me a quest
suggest a quest
i want to do a quest
quests i can do
quests for me
which quests can i finish
any easy quests
what are my remaining quests
what quests do i have left
how many quests have i done
short quests
best quests for xp
whats a quick quest
next quest
what f2p quests are there""")
add('goal',r'\w+',"""what should i do
what do i do now
help me progress
what should i do today
help me out
im bored
give me something to do
im new what do i do
what should a beginner do
what do i do first
whats next
i dont know what to do
what are some good goals
where do i start
how do i start playing
what should i focus on
help me with my account
rate my account
how am i doing
what should i work towards""")
add('gear',r'(?i)rune|adamant|shortbow|amulet|cape|boots|mithril|staff|bow|leather|dragonhide|none|no \w+ in|can.t find|empty',"""what armor should i use
what armour can i wear
best armour i can wear
help me with gear
help me pick a weapon
what gear should i get
whats my best weapon
what weapon can i use
best sword for me
best helmet
what boots should i wear
best shield for me
best f2p armour
best f2p gear
what should i upgrade
what do i wear for melee
what gear for training strength
best bow for me
what staff should i use
what do i wear for ranged
gear for magic
best range gear
melee setup
best in slot f2p
bis for me
upgrade my gear
what amulet should i use""")
add('food',r'(?i)heal|Cooking|hitpoints',"""what food should i use
best food
what do i eat
whats good food for bossing
cheap food
what heals the most
what food can i cook
i need food
how much does lobster heal
how much does a swordfish heal
how much hp does a lobster heal""")
add('skill level',r'\b(49|38|50|68)\b',"""whats my strength level
my strength level
what is my str
strength level
how high is my defence
what level is my magic
show me my ranged level
what level am i in prayer
whats my prayer at""")
add('stats',r'63|1,?166|lowest|\d',"""whats my combat level
what is my total level
my stats
show me my stats
what are my levels
what are my skills
whats my highest skill
whats my lowest skill
whats my best skill
what combat level am i
how close am i to next combat level
when do i level up
closest skill to leveling""")
add('xp',r'xp|XP|experience',"""how much xp until 50 strength
how much xp to next strength level
xp to 50 strength
xp to level strength
how much more xp do i need for strength
how long until 50 strength
xp needed for 99 strength
how far am i from 60 mining
how much xp for 70 fishing
how much xp is level 70
how much xp do i have in strength
how many hill giants until 50 strength
how many lobsters to 60 fishing
how many willows to 60 woodcutting
how many bones to 50 prayer""")
add('bank',r'(?i)bank|worth|gp|coin|inventory|wearing',"""how rich am i
how much money do i have
how much gp do i have
whats my bank worth
whats in my bank
do i have any lobsters
how many lobsters do i have
do i own a rune scimitar
is there a rune scimitar in my bank
what am i carrying
whats in my inv
what am i wearing
whats my gear worth
what should i sell
whats the most expensive thing i own""")
add('where',r'(?i)take you|guide you|buy|stock|Exchange|dropped|carry|fountain|trees|Say |find|around|look|head|try|near|closest|at |in ',"""where are cows
where can i find cows
where do i find goblins
find me cows
where are chickens
i need cowhides
where do i get cowhide
where can i get feathers
where is varrock
where is the grand exchange
where's bob
where can i find a spinning wheel
where is the wizards tower
where can i smelt ore
where can i cook
where can i smith
where can i tan hides
where can i fish
where can i mine
where can i chop trees
where can i mine coal
where to mine iron ore
best place to fish lobsters
where do i catch swordfish
where can i find willows
where is the champions guild
where do i find clay
whats the nearest altar
where can i recharge my prayer
where can i bury bones
where is the monastery
where can i buy food
where is the general store
where do i buy a pickaxe
where can i buy runes
where can i buy arrows
where can i sell stuff
closest tree
nearest range
nearest water""")
add('nav',r'NAVIGATE',"""take me to varrock
bring me to lumbridge
i want to go to falador
go to draynor
i need to get to al kharid
how do i get to edgeville
how do i get to varrock
whats the way to the grand exchange
show me where hill giants are
walk me to the bank
lets go to varrock
get me to lumbridge
path to falador
lead me to the cows
i wanna go to the ge
can you take me to hans
can you show me how to get to port sarim
route to obor
get to karamja
help me get to varrock
help me find obor
mark the way to falador
fastest way to lumbridge
nearest bank take me there
take me to the nearest bank
take me to a bank
bank
i need a bank
take me to a furnace""")
add('how',r'(?i)need|the mark|you.re \d|Requirements|make|combine|gather|smith|using|at a|at an|level',"""how do i make a rune scimitar
how to make bread
how do i smelt steel
how do i make steel bars
make a pizza
i want to make a strength potion
how do i make strength potions
what do i need for a strength potion
how do i make leather armour
how do i craft a gold amulet
how to make pie
how do i cook lobster
what level to cook lobster
what level do i need to cook swordfish
what level to mine coal
what level for rune ore
what level can i fish lobsters
what level do i need to chop yews
when can i mine mithril
can i mine mithril
can i cook lobsters
can i chop yews
what level to smith steel
what level do i need for rune armour
can i wear adamant
what level for adamant armour
what level do i need for obor""")
add('fight',r'(?i)level|aggressive|style|weak|hitpoints|defence',"""help me kill obor
help me beat obor
how do i kill elvarg
i want to kill bryophyta
obor guide
obor strategy
obor tips
can i kill obor
can i beat elvarg
should i fight obor
am i strong enough for obor
what do i need for bryophyta
how hard is obor
how hard does obor hit
whats obors max hit
what is obor weak against
best way to kill hill giants
whats the weakness of moss giants
how do i kill a lesser demon
what level is a lesser demon
is a black knight aggressive""")
add('drops',r'(?i)drop|after|carry|odds|from|get',"""what do hill giants drop
hill giant drops
hill giant loot
hill giants drop table
obor drops
whats the drop rate of a giant key
how rare is a giant key
where do i get a giant key
how do i get a mossy key
what drops runes
what drops coal
who drops limpwurt roots
what monster drops big bones
best thing dropped by moss giants
where do big bones come from
does anything drop rune scimitar
how do i get dragon bones""")
add('quest',r'(?i)quest|begins|Length|medium|start|need|requires|reward|done|finished|step|ready|\[',"""help me with cooks assistant
how do i do cooks assistant
cooks assistant guide
cooks assistant
start cooks assistant
where do i start romeo and juliet
what do i need for demon slayer
have i done cooks assistant
did i finish dragon slayer
is cooks assistant done
can i do dragon slayer
dragon slayer reqs
how do i start dragon slayer
what does cooks assistant give
is dragon slayer worth it
how long does dragon slayer take
how many quest points for dragon slayer
how many quest points do i have
walk me through cooks assistant""")
add('price',r'\[price|gp',"""price of lobster
how much is a lobster
lobster price
whats a rune scimitar worth
price check rune platebody
pc rune scim
how much does coal sell for
whats coal going for
value of big bones
cost of a bond
is a rune scimitar expensive
how much for 100 lobsters
how much are 1000 coal""")
add('info',r'.{25,}',"""what is a clue scroll
what is slayer
what is a bond
what does prayer do
what does defence do
what does strength do
whats the point of agility
what is the grand exchange
what are random events
what is f2p
difference between f2p and members
is membership worth it
what do members get
how does combat work
what is the wilderness
is the wilderness dangerous
what level wilderness can i teleport from
what is the duel arena
what is a safespot
what is alching
how do i alch
what is high alchemy
how do i use magic
how do i teleport
how do i teleport to varrock
what runes do i need for varrock teleport
what level is varrock teleport
what level is high alch
what runes for fire strike
best spell for me
what spells can i cast
what prayers can i use
what level is protect from melee
what does protect from melee do
how do i restore prayer
how do i restore run energy
how do i lose weight
how do i get more run energy
how do i heal
how do i save my stuff when i die
do i lose my items if i die
where do i respawn
how do i get my stuff back
how do i trade
how do i join a clan
how do i add friends
how do i bank
how do i sell on the ge
how do i buy a bond
how do i get a pet
what is a pet
how do i do clue scrolls
what are achievement diaries
how do i hide my roofs
what is ironman
should i be an ironman
what is a skillcape
how do i get a skillcape
what does the strength cape do""")
add('lore',r'.{25,}',"""who is saradomin
who is zamorak
tell me about guthix
who is the duke of lumbridge
who is king roald
who is bob
who is elvarg
what is misthalin
history of varrock
who are the imcando dwarves
what is crandor
who killed delrith""")
add('sage',r'.{4,}',"""what can i ask you
what can you do
how do you work
can you see my bank
can you see my screen
do you use the internet
are you ai
can you play for me
can you bot for me
do my quests for me
kill it for me
follow me
come here
go away
leave
stay
where are you
change your outfit
how do i change your look
how do i move the button
settings
do you know everything
are you always right
where do you get your info
whats your favourite food
whos your best friend
do you have a wife
sing me a song
tell me a riddle
dance
say something
talk to me
im lonely
you there
guess what
i like you
youre old
youre slow
can i trust you
what is your quest
do you like cats
are you a wizard
cast a spell
give me money
can i have some gp
free stuff pls
lend me 10k""")
add('chat',r'.{3,}',"""good stuff
youre welcome
sorry
my bad
im back
im hungry
im so close
almost 99
i got 50 strength
just hit 70 mining
i lost my stuff
i got scammed
i got pked
someone killed me
im lagging
this quest is annoying
i cant find it
it doesnt work
that didnt work
it says cant reach
im done for today
its late
merry christmas
happy new year
happy birthday
its my birthday
whats new
how was your day
nice hat
cool beard
wow
hmm
what
who
where
when
ok thanks
no thanks
maybe
sure why not
i guess
lets do it
im ready
not now""")
add('minigame',r'.{20,}',"""what minigames can i do
f2p minigames
best minigame
what is castle wars
how do i play castle wars
what is soul wars
fun things to do
what can i do with friends
how do i get a slayer task
what slayer master should i use
who is the best slayer master
what slayer monsters can i kill
what can i pickpocket
what should i pickpocket
what agility course should i do
best agility course for me
what can i grow
what should i plant
what can i hunt
what can i build
what bones should i use
what logs should i burn
what should i cook
what should i smith
what should i craft
what should i fletch
what should i mine
what should i fish
what should i chop
what potions can i make""")
# Questions learned from the log: question<TAB>pattern the answer must contain
for line in open('tools/question-tests/learned.tsv',encoding='utf8'):
    if line.strip() and not line.startswith('#'):
        q,e=line.rstrip('\n').split('\t'); add('learned',e,[q])
json.dump(B,open('build/question-tests/questions.json','w'))
open('build/question-tests/questions.txt','w').write('\n'.join(q for _,_,q in B)+'\n')
print(len(B))
