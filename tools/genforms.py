import json, re, sys, os
bz=set(json.load(open(sys.argv[4])))
NOT_FORMS={'ENCHANTED_COOKIE','SIMPLE_CARROT_CANDY','SUNFLOWER_OIL','PRICKLY_KISS','ENCHANTED_PAPER','ENCHANTED_BREAD','SILVER_FANG','ACACIA_BIRDHOUSE','MANGROVE_GEM','SMALL_ENCHANTED_CHEST','MINNOW_BAIT'}
coll = json.load(open(sys.argv[1]))
neudir = sys.argv[2]
strip = lambda s: re.sub('§.', '', s or '').strip()
items = {}
for f in os.listdir(neudir):
    try: d = json.load(open(os.path.join(neudir, f)))
    except Exception: continue
    if not d: continue
    iid = d.get('internalname') or f[:-5]
    items[iid] = d
def recipes(d):
    out = []
    if isinstance(d.get('recipe'), dict): out.append((d['recipe'], 1))
    for r in d.get('recipes') or []:
        if r.get('type', 'crafting') == 'crafting': out.append((r, r.get('count', 1) or 1))
    return out
def single(r):
    ing = None; total = 0
    for k in ['A1','A2','A3','B1','B2','B3','C1','C2','C3']:
        v = r.get(k) or ''
        if not v: continue
        i, _, c = v.rpartition(':')
        if not i: i, c = v, '1'
        if ing is not None and i != ing: return None
        ing = i; total += int(float(c))
    return (ing, total) if ing else None
singles = []
for iid, d in items.items():
    for r, cnt in recipes(d):
        s = single(r)
        if s: singles.append((iid, s[0], s[1] / cnt))
special = {'MUSHROOM_COLLECTION': ['RED_MUSHROOM', 'BROWN_MUSHROOM'],
           'GEMSTONE_COLLECTION': []}
out = {'source': 'Hypixel collections resource %s + NEU repo recipes' % coll.get('version'), 'categories': {}}
bases = set()
for cat, v in coll['collections'].items():
    for cid in v['items']: bases.add(cid.replace(':', '-'))
for cat, v in coll['collections'].items():
    cats = out['categories'].setdefault(cat, {'name': v.get('name', cat.title()), 'collections': {}})
    for cid, c in v['items'].items():
        neu = cid.replace(':', '-')
        roots = special.get(cid, [neu])
        forms = {r: 1 for r in roots}
        changed = True
        while changed:
            changed = False
            for res, ing, units in singles:
                if ing in forms and res not in forms and res not in bases and res.replace('-', ':') not in NOT_FORMS:
                    u = forms[ing] * units
                    if res.replace('-', ':') not in bz and not (u == 9 and not res.startswith('ENCHANTED_')): continue
                    forms[res] = u; changed = True
        fl = []
        for fid, u in sorted(forms.items(), key=lambda x: x[1]):
            d = items.get(fid, {})
            fl.append({'id': fid.replace('-', ':'), 'name': strip(d.get('displayname')) or c['name'], 'units': int(u) if u == int(u) else u})
        cats['collections'][cid] = {'name': c['name'], 'maxTiers': c.get('maxTiers'),
            'tiers': [t['amountRequired'] for t in c.get('tiers', [])], 'forms': fl}
seen={}
for cat, v in out['categories'].items():
    for cid, c in v['collections'].items():
        keep=[]
        for f in c['forms']:
            if f['id'] in seen: print('DUP', f['id'], seen[f['id']], cid); continue
            seen[f['id']]=cid; keep.append(f)
        c['forms']=keep
json.dump(out, open(sys.argv[3], 'w'), indent=1)
for cat, v in out['categories'].items():
    for cid, c in v['collections'].items():
        print(cat, cid, c['name'], [(f['id'], f['units']) for f in c['forms']])
