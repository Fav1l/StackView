import json, re, sys, hashlib, collections
from pathlib import Path
sys.stdout.reconfigure(encoding='utf-8')
root = Path(r'E:\StackView\docs\samples')
out = []
def P(*a):
    s=' '.join(str(x) for x in a); print(s); out.append(s)
def sha(p): return hashlib.sha256(p.read_bytes()).hexdigest()
for p in sorted(root.glob('*')):
    if p.is_file(): P('FILE', p.name, p.stat().st_size, 'sha256='+sha(p)[:16])
y = json.loads((root/'yuedu-shuyuan.json').read_text(encoding='utf-8-sig'))
c = json.loads((root/'yiciyuan-74.decoded.json').read_text(encoding='utf-8'))
P('YICHIYUAN decoded sha256=', sha(root/'yiciyuan-74.decoded.json')[:16])
JSR = re.compile(r'@js:|<js>|</js>|java\.|@webview|@webView|<put|@put', re.I)
def pickflat(s):
    return [s.get(k,'') for k in ('ruleSearchUrl','ruleSearchList','ruleSearchName','ruleSearchAuthor','ruleSearchCoverUrl','ruleSearchNoteUrl','ruleSearchKind','ruleSearchLastChapter','ruleBookName','ruleBookAuthor','ruleBookUrlPattern','ruleBookKind','ruleBookLastChapter','ruleIntroduce','ruleCoverUrl','ruleChapterList','ruleChapterName','ruleContentUrl','ruleContentUrlNext','ruleBookContent','ruleBookContentDecoder') if isinstance(s.get(k), str)]
def picknested(s):
    vs=[s.get('searchUrl','')]
    for grp in ('ruleSearch','ruleBookInfo','ruleToc','ruleContent','ruleExplore'):
        g=s.get(grp)
        if isinstance(g,dict): vs += [v for v in g.values() if isinstance(v,str)]
    if s.get('exploreUrl'): vs.append(str(s['exploreUrl']))
    return vs
for nm, d, picker in [('yuedu', y, picknested), ('yiciyuan', c, pickflat)]:
    P('='*18, nm, '='*18)
    js = [s for s in d if any(JSR.search(v) for v in picker(s))]
    static = [s for s in d if s not in js]
    P('total', len(d), 'js_or_advanced', len(js), f'{len(js)/len(d):.1%}', 'no-js-signal', len(static), f'{len(static)/len(d):.1%}')
    P('loginUrl nonempty', sum(1 for s in d if s.get('loginUrl')), 'header nonempty', sum(1 for s in d if s.get('header') or s.get('httpUserAgent')))
    if nm=='yuedu':
        en=[s for s in d if s.get('enabled')]; dis=[s for s in d if not s.get('enabled')]
        P('enabled', len(en), 'disabled', len(dis))
        P('enabled no-js:', [s.get('bookSourceName') for s in en if s not in js])
        P('enabled js:', [s.get('bookSourceName') for s in en if s in js])
        P('static all names:', [s.get('bookSourceName') for s in static])
        P('disabled groups', collections.Counter(s.get('bookSourceGroup') for s in dis))
        P('enabled loginUrl', [(s.get('bookSourceName'), bool(s.get('loginUrl'))) for s in en])
    else:
        P('static names sample', [s.get('bookSourceName') for s in static][:20])
        P('static with login', sum(1 for s in static if s.get('loginUrl')))
        P('sources with loginUrl', sum(1 for s in d if s.get('loginUrl')))
        P('sources with decoder fields', sum(1 for s in d if s.get('ruleBookContentDecoder') or s.get('ruleCoverDecoder')))
        # types of all sources
        P('bookSourceType counts', collections.Counter(str(s.get('bookSourceType')) for s in d))
        P('serialNumber', collections.Counter(s.get('serialNumber') for s in d).most_common(3))
        # subtype examples
        for t in ('0','1','3'):
            P('type',t,'names', [(s.get('bookSourceName'), s.get('bookSourceUrl')) for s in d if str(s.get('bookSourceType'))==t][:12])
# yuedu rule selector forms
forms=collections.Counter()
for s in y:
    for grp in ('ruleSearch','ruleBookInfo','ruleToc','ruleContent'):
        g=s.get(grp) or {}
        for v in g.values():
            if not isinstance(v,str): continue
            for pat,name in [(r'@css:','css'),(r'@xpath:','xpath'),(r'@json:','json'),(r'@js:','js'),(r'<js>','js-tag'),(r'^\s*//','xpath-implicit'),(r'^\s*class\.','legado-class'),(r'^\s*tag\.','legado-tag'),(r'^\s*id\.','legado-id'),(r'##','regex'),(r'\{\{','template')]:
                if re.search(pat, v): forms[name]+=1; break
P('yuedu field selector forms (first match only)', forms)
# yiciyuan field usage counts
for k in ['@js:','java.','<js>','@css:','@xpath:','@json:','//','##','{{','<put']:
    n=sum(1 for s in c if any(k in v for v in pickflat(s)))
    P('yiciyuan sources containing',k,n)
