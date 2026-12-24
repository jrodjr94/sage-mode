import json
S=json.load(open('src/main/resources/com/sagemode/skills.json'))['skills']
TR=r"Pandemonium|guide says|guide, at|guide \(you|for level|\b[Aa]t \d+|[Yy]ou.re \d+|[Ww]ith \d+|level \d+|\d+ \w+|members"
F=[(TR,"""help me train {s}
can you help me train {s}
i want to train {s}
i wanna level {s}
train {s}
{s} training
{s} guide
{s}
how do i get my {s} up
how do i train {s}
best way to train {s}
fastest way to level {s}
fastest {s} xp
best {s} xp
afk {s}
cheapest way to train {s}
where can i train {s}
where should i train {s}
what should i do to train {s}
how do i level up my {s}
my {s} sucks
my {s} is so low
im bad at {s}
i need better {s}
{s} 1 to 99
how do i get to 70 {s}
{s} from 40 to 60
should i train {s}
yo how do i get my {s} up bro
whats the move for {s}
f2p {s} training
{s} method for my level"""),
(r"(?i)^(?!.*combat level of).{20,}","""{s} tips
tips for training {s}
any advice for {s}
what is {s}
what does {s} do
how does {s} work
why should i train {s}
is {s} worth it
is {s} useful
what do i need for {s}
what do i need to train {s}
what gear for {s}
how do i start {s}
{s} for beginners
is {s} members only
is {s} f2p
what boosts {s}
how do i boost {s}
quests that give {s} xp
{s} quests
what does {s} unlock
{s} unlocks
what do i unlock next in {s}
what can i do at my {s} level
what can i do at 60 {s}
can i make money with {s}
{s} money making
{s} pet
{s} outfit
{s} guild
where is the {s} guild
does {s} affect combat level
whats the max {s} level"""),
(r"(?i)cape","""{s} cape
how do i get the {s} cape"""),
(r"\d","""whats my {s} level
my {s} level
how high is my {s}
{s} level
how much xp to next {s} level
how much more xp do i need for {s}
how much xp do i have in {s}
how much xp for 70 {s}
how far am i from 60 {s}
how long till 99 {s}
what {s} level am i""")]
B=[]
for k in S:
    for e,qs in F:
        for q in qs.split('\n'): B.append((k['name'],e,q.replace('{s}',k['name'].lower())))
json.dump(B,open('build/question-tests/skill_questions.json','w')); open('build/question-tests/skill_questions.txt','w').write('\n'.join(b[2] for b in B)+'\n'); print(len(B))
