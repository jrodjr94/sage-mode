import json,re,sys,collections
B=json.load(open('build/question-tests/'+sys.argv.pop(1)+'.json')); L=open('build/question-tests/answers.txt').read().split('\n')
A=[];
for i,l in enumerate(L):
    if l.startswith('> '): A.append((l[2:].rsplit('  [',1)[0],L[i+1].strip() if i+1<len(L) else ''))
assert len(A)==len(B),(len(A),len(B))
WEAK=re.compile(r"under .{2,40}: |what my scrolls say about|From the scroll on|did you mean|do you mean|you mean |Which one:|is it .* or .*\?$|Did you say|might fit|Could it be|stumped|Not one scroll|come up empty|lost me|What's this about|no, nothing|gap in my library|beyond my scrolls, I think|quite follow|sages get stumped|three scrolls upside|not sure what you're|Say that another way|both puzzled|^null|can't find (?!a quest left)|don't say|borders of Gielinor|only cover this realm|Outside matters|no scroll of mine|not my realm|Wise as I am|isn't mentioned")
bad=collections.OrderedDict(); n=collections.Counter(); ok=collections.Counter()
for (c,e,q),(aq,a) in zip(B,A):
    k=c.split(':')[0]; n[k]+=1
    if WEAK.search(a) or not re.search(e,a): bad.setdefault(k,[]).append((q,a))
    else: ok[k]+=1
print(' '.join(f"{k} {ok[k]}/{n[k]}" for k in n),'| TOTAL',sum(ok.values()),'/',len(B))
w=int(sys.argv[1]) if len(sys.argv)>1 else 110
only=sys.argv[2].split(',') if len(sys.argv)>2 else None
for k,v in bad.items():
    if only and k not in only: continue
    print('##',k)
    for q,a in v: print('  ',q,'=>',a[:w])
if len(sys.argv)>3:
    for (c,e,q),(aq,a) in zip(B,A):
        if c.split(':')[0] in sys.argv[3].split(','): print('  .',q,'=>',a[:w])
if sum(ok.values())<0.97*len(B): sys.exit('Too many wrong answers')
