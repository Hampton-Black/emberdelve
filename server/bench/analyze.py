import json,glob,os,sys,collections
S=os.path.dirname(os.path.abspath(__file__))
models={m['id']:m['model_spec']['pricing'] for m in json.load(open(S+'/models.json'))['data']}
def cost(m,calls):
    p=models[m]; return sum(c['promptTokens']*p['input']['usd']+c['completionTokens']*p['output']['usd'] for c in calls)/1e6
def pct(v,q):
    v=sorted(v); return v[min(len(v)-1,int(round(q*(len(v)-1))))] if v else None
groups=collections.defaultdict(list)
for f in sorted(glob.glob(S+'/results/P_*.json')):
    k=os.path.basename(f).rsplit('_',1)[0]; groups[k].append(json.load(open(f)))
for k,runs in groups.items():
    m=runs[0]['prose']
    calls=[c for r in runs for c in r['proseCalls']]
    tcalls=[c for r in runs for c in r['toolCalls']]
    errs=[e for r in runs for t in r['turns'] for e in t['errors']]+[c['error'] for c in calls if c['error']]
    ttft=[c['ttftMs'] for c in calls if c['ttftMs']>=0]
    chars=[sum(len(x) for x in t['narration']) for r in runs for t in r['turns']]
    nonempty=[c for c in chars if c>0]
    over=sum(1 for c in nonempty if c>400)
    print(f"{k:14s} runs={len(runs)} turns={[len(r['turns']) for r in runs]} endings={[r['ending'] for r in runs]}")
    print(f"   prose calls={len(calls)} ttft med={pct(ttft,.5)} p90={pct(ttft,.9)} max={max(ttft) if ttft else None}  chars med={pct(nonempty,.5)} p90={pct(nonempty,.9)} >400: {over}/{len(nonempty)} empty={len(chars)-len(nonempty)}")
    print(f"   $/session prose={cost(m,calls)/len(runs):.3f} tools={cost('claude-haiku-5-5',tcalls)/len(runs):.3f} promptTok med={pct([c['promptTokens'] for c in calls],.5)} reasonTok/call={sum(c['reasoningTokens'] for c in calls)/max(1,len(calls)):.0f} errs={len(errs)} {errs[:2]}")
    for r in runs:
        ev=[json.loads(l) for l in open(r['session'])]
        tc=[e for e in ev if e['type']=='tool_call_issued']
        acc=collections.Counter((e['phase'][0],e.get('tool') or e.get('name'),e['accepted']) for e in tc)
        facts=sum(1 for e in ev if e['type'] in ('fact_asserted',))
        print('     ',os.path.basename(r['session']), 'rej=',sum(1 for e in tc if not e['accepted']), 'facts=',facts, 'types=',dict(collections.Counter(e['type'] for e in ev).most_common(8)))
if len(sys.argv)>1:
    for f in sorted(glob.glob(S+'/results/'+sys.argv[1]+'.json')):
        r=json.load(open(f)); print('\n=====',os.path.basename(f), r['prose'])
        for t in r['turns']:
            print('>>',t['input'][:160]); [print('   ',x) for x in t['narration']]
