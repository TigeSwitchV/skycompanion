import json, sys, os, concurrent.futures, urllib.request
out = sys.argv[2]; os.makedirs(out, exist_ok=True)
ids = [i['id'] for i in json.load(open(sys.argv[1]))['items']]
def get(i):
    p = os.path.join(out, i.replace(':','-') + '.json')
    if os.path.exists(p): return
    try:
        with urllib.request.urlopen('https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/items/%s.json' % i.replace(':','-'), timeout=30) as r:
            open(p,'wb').write(r.read())
    except Exception as e:
        open(p,'w').write('{}')
with concurrent.futures.ThreadPoolExecutor(48) as ex: list(ex.map(get, ids))
