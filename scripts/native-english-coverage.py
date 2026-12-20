#!/usr/bin/env python3
"""Extract Kotlin UI literals and native dictionary requests from source, not cross-platform mirrors.

Run with --check to reject measured Arabic fallback or unreviewed direct UI literals. Dynamic requests
are listed separately, not silently counted as covered. Use runtime tests for data, computed text and
indirect cases that static lexical analysis cannot prove. No Android SDK or web checkout is needed.
"""
import argparse
import bisect
import collections
import dataclasses
import json
import pathlib
import re
import sys
import unicodedata


@dataclasses.dataclass(frozen=True)
class Token:
    kind: str
    text: str
    offset: int


def lex(src):
    """Kotlin strings may contain quoted code inside ${...}; keep the outer token together."""
    end = len(src)

    def scan_quote(i, quote):
        j = i + len(quote)
        while j < end:
            if src.startswith(quote, j):
                return j + len(quote)
            if quote != '\"\"\"' and src[j] == '\\':
                j += 2
                continue
            if quote != "'" and src.startswith('${', j):
                j += 2
                depth = 1
                while j < end and depth:
                    if src.startswith('\"\"\"', j):
                        j = scan_quote(j, '\"\"\"')
                    elif src[j] in ('\"', "'"):
                        j = scan_quote(j, src[j])
                    else:
                        if src[j] == '{':
                            depth += 1
                        elif src[j] == '}':
                            depth -= 1
                        j += 1
                continue
            j += 1
        return end

    i = 0
    while i < end:
        c = src[i]
        if c.isspace():
            i += 1
        elif src.startswith('//', i):
            j = src.find('\n', i)
            i = end if j < 0 else j + 1
        elif src.startswith('/*', i):
            i += 2
            nesting = 1
            while i < end and nesting:
                if src.startswith('/*', i):
                    nesting += 1
                    i += 2
                elif src.startswith('*/', i):
                    nesting -= 1
                    i += 2
                else:
                    i += 1
        elif c in ('\"', "'"):
            quote = '\"\"\"' if src.startswith('\"\"\"', i) else c
            j = scan_quote(i, quote)
            body = src[i + len(quote):j - len(quote)]
            is_template = c != chr(39) and bool(re.search(r'(?<!\\)\$(?:\{|[A-Za-z_])', body))
            if quote != '\"\"\"' and not is_template:
                body = re.sub(r'\\u([0-9a-fA-F]{4})|\\(.)', lambda m: chr(int(m[1], 16)) if m[1] else {'n':'\n','r':'\r','t':'\t','b':'\b'}.get(m[2], m[2]), body)
            yield Token('char' if c == chr(39) else 'template' if is_template else 'string', body, i)
            i = j
        else:
            m = re.match(r'[A-Za-z_][A-Za-z_0-9]*|->|::|\?\.|[^\s]', src[i:i + 256])
            if m is None:
                i += 1
                continue
            v = m.group(0)
            yield Token('id' if re.fullmatch(r'[A-Za-z_][A-Za-z_0-9]*', v) else 'symbol', v, i)
            i += len(v)


def template_parts(token, text):
    """Return only literal display segments, and lex interpolation code separately."""
    body = token.text
    prefix = 3 if text.startswith('"""', token.offset) else 1
    j = 0
    displayed = []
    inner = []
    while j < len(body):
        if body[j] == '\\' and prefix == 1:
            displayed.append(body[j:j+2])
            j += 2
        elif body.startswith('${', j):
            start = j+2
            depth = 0
            inside = []
            for t in lex(body[start:]):
                if t.kind == 'symbol' and t.text == '}' and depth == 0:
                    j = start+t.offset+1
                    break
                if t.kind == 'symbol' and t.text in ('{', '}'):
                    depth += 1 if t.text == '{' else -1
                inside.append(dataclasses.replace(t,offset=token.offset+prefix+start+t.offset))
            else:
                displayed.append(body[j:])
                break
            inner.append(inside)
        elif body[j]=='$' and (m:=re.match(r'\$[A-Za-z_][A-Za-z_0-9]*',body[j:])):
            j+=len(m[0])
        else:
            displayed.append(body[j])
            j+=1
    return ''.join(displayed),inner


def simple_if_options(tokens):
    if len(tokens)<6 or tokens[0].text!='if' or tokens[1].text!='(':
        return []
    depth=0
    for i,t in enumerate(tokens[1:],1):
        if t.kind=='symbol' and t.text in ('(',')'):
            depth+=1 if t.text=='(' else -1
            if depth==0:
                a=tokens[i+1:]
                if len(a)==3 and a[0].kind=='string' and a[1].text=='else' and a[2].kind=='string':
                    return [a[0],a[2]]
                return []
    return []


DOMAINS = {'CommunityChrome':'community', 'ProTravelChrome':'pro', 'TransitServicesChrome':'transit', 'WorshipChrome':'worship'}
SINK = {'Text', 'Muted', 'MutedText', 'Bold', 'Body', 'Amber', 'RfButton', 'RfButtonSecondary', 'SmallButton', 'TChip', 'RfChip', 'SectionTitle', 'EmptyState', 'LoadingState', 'ScreenScaffold'}
NAMED_SINK = {'text', 'title', 'hint', 'label', 'contentDescription', 'placeholder'}
ARABIC = lambda s: any('ARABIC' in unicodedata.name(c, '') and c.isalpha() for c in s)


def arguments(tokens, opening):
    """Top-level arguments, with offsets and calls inside each argument preserved."""
    result = []
    depth = 0
    start = opening + 1
    for i in range(start, len(tokens)):
        t = tokens[i]
        if t.kind == 'symbol':
            if t.text in ('(', '[', '{'):
                depth += 1
            elif t.text in (')', ']', '}'):
                if depth == 0:
                    if i > start:
                        result.append(tokens[start:i])
                    return result
                depth -= 1
            elif depth == 0 and t.text == ',':
                if i > start:
                    result.append(tokens[start:i])
                start = i + 1
    return result


def named(arg):
    if len(arg) >= 3 and arg[0].kind == 'id' and arg[1].text == '=':
        return arg[0].text, arg[2:]
    return None, arg


def parse_dictionary(tokens):
    for i in range(len(tokens) - 1):
        if tokens[i].text == 'val' and tokens[i+1].text == 'en':
            opening = next((j for j in range(i + 2, min(i+35, len(tokens)-1)) if tokens[j].text == 'mapOf' and tokens[j+1].text == '('), None)
            if opening is not None:
                return {a[0].text:a[2].text for a in arguments(tokens, opening + 1) if len(a) == 3 and a[0].kind=='string' and a[1].text=='to' and a[2].kind=='string'}
    return {}


def ts(tokens, i):
    return tokens[i].text if 0 <= i < len(tokens) else None


def constants_for(tokens):
    for i in range(len(tokens)-4):
        if ts(tokens,i) != 'val' or tokens[i+1].kind != 'id':
            continue
        if ts(tokens,i+2)=='=' and tokens[i+3].kind=='string' and ts(tokens,i+4) not in ('+', '.', '?.'):
            yield tokens[i+1].text, tokens[i+3], ts(tokens,i-1)=='const'


def report(root):
    srcroot=root/'app/src/main/java'
    dictdir=srcroot/'eg/rafeeq/app/i18n'
    if not dictdir.is_dir():
        raise ValueError(f'Kotlin source root does not exist: {dictdir}')
    files={}
    for path in sorted(srcroot.rglob('*.kt')):
        text=path.read_text(encoding='utf-8')
        files[path]=(list(lex(text)),[i for i,c in enumerate(text) if c=='\n'],text)
    maps={}
    for p,(t,_,text) in files.items():
        if p.parent==dictdir and (p.stem.endswith('Chrome') or p.stem=='DictData'):
            d=parse_dictionary(t)
            if not d:
                raise ValueError(f'English dictionary not read: {p.relative_to(root)}')
            maps[p.stem]=d
    public_consts={}
    function_counts=collections.Counter()
    for p,(t,_,text) in files.items():
        if p.parent==dictdir:
            continue
        function_counts.update(x.text for x,y in zip(t[1:],t) if y.text=='fun' and x.kind=='id')
        # Named Kotlin objects often live in a differently named file, e.g. ManualPro in ProManual.kt.
        # Resolve only the unique declaration for a qualified const reference.
        declared={}
        for i,x in enumerate(t[:-2]):
            if x.text=='object' and t[i+1].kind=='id' and t[i+2].text=='{':
                declared[i+2]=t[i+1].text
        scope=[]
        object_at={}
        for i,x in enumerate(t):
            if x.kind=='symbol' and x.text=='{':
                scope.append(declared.get(i))
            elif x.kind=='symbol' and x.text=='}' and scope:
                scope.pop()
            if ts(t,i)=='val' and ts(t,i-1)=='const' and any(scope):
                object_at[t[i+3].offset if i+3<len(t) else -1]=next(v for v in reversed(scope) if v)
        for name,value,is_const in constants_for(t):
            if is_const and value.offset in object_at:
                key=(object_at[value.offset],name)
                public_consts[key]=None if key in public_consts else (p,value)
    rows=[]
    raw=[]
    dynamic=[]

    def location(p,t):
        return {'file':str(p.relative_to(root)), 'line':bisect.bisect_left(files[p][1], t.offset)+1}

    def lookup(p,call,domain,key,fallback=None,origin=None):
        if domain=='DictData':
            if not ARABIC(fallback or key):
                return
        elif not ARABIC(key):
            return
        value=maps[domain].get(key)
        issue=None if value and value.strip() and not ARABIC(value) else 'missing, blank or Arabic English value'
        fields=lambda text: set(re.findall(r'\{([A-Za-z_][A-Za-z_0-9]*)\}',text))
        if issue is None and fields(fallback or key)!=fields(value):
            issue='English value changes the template fields'
        row={**location(p,call),'dictionary':domain,'domain':DOMAINS.get(domain,domain),'key':key,'status':'missing' if issue else 'covered'}
        if issue:
            row['reason']=issue
        if origin:
            row['keyOrigin']=location(*origin)
        rows.append(row)

    for p,(t,_,text) in files.items():
        if p.parent==dictdir:
            continue
        # Represent simple constant aliases and leaf helper functions without guessing dynamic data.
        aliases={}
        for i in range(len(t)-6):
            if ts(t,i) in maps and ts(t,i+1)=='.' and ts(t,i+2)=='tr' and ts(t,i+3)=='(' and ts(t,i-1)=='=':
                j=i-2
                depth=0
                if ts(t,j)!=')':
                    continue
                while j>=0:
                    if ts(t,j)==')':
                        depth+=1
                    elif ts(t,j)=='(':
                        depth-=1
                        if not depth:
                            break
                    j-=1
                if j>=2 and ts(t,j-2)=='fun' and ts(t,j+1)==ts(t,i+4) and ts(t,i+5)==')':
                    aliases[ts(t,j-1)]=ts(t,i)
        streams=[t]
        template_display={}
        for stream in streams:
            for q in stream:
                if q.kind=='template':
                    literal,inside=template_parts(q,text)
                    template_display[q.offset]=literal
                    streams.extend(inside)
        for t in streams:
            for i,token in enumerate(t):
                if token.kind!='id':
                    continue
                x=token.text
                domain=None
                opening=None
                if x in maps and ts(t,i+1)=='.' and ts(t,i+2)=='tr' and ts(t,i+3)=='(':
                    domain=x
                    opening=i+3
                elif x=='Strings' and [ts(t,i+j) for j in (1,2,3)]==['.','t','(']:
                    domain='DictData'
                    opening=i+3
                elif x in aliases and ts(t,i+1)=='(' and ts(t,i-1) not in ('fun','.'):
                    domain=aliases[x]
                    opening=i+1
                if domain:
                    a=arguments(t,opening)
                    if not a:
                        continue
                    source=named(a[0])[1]
                    fallback=named(a[1])[1][0].text if domain=='DictData' and len(a)>1 and named(a[1])[1][0].kind=='string' else None
                    options=[]
                    if len(source)==1 and source[0].kind=='string':
                        options=[(source[0],None)]
                    elif len(source)==3 and source[1].text=='.' and public_consts.get((source[0].text,source[2].text)):
                        pp,val=public_consts[(source[0].text,source[2].text)]
                        options=[(val,(pp,val))]
                    elif choices:=simple_if_options(source):
                        options=[(a,(p,a)) for a in choices]
                    elif source and source[0].text=='when':
                        arms=[source[j+1] for j,arm in enumerate(source[:-1]) if arm.text=='->']
                        if arms and all(a.kind=='string' for a in arms):
                            options=[(a,(p,a)) for a in arms]
                    if options:
                        for key,origin in options:
                            lookup(p,token,domain,key.text,fallback,origin)
                    else:
                        dynamic.append({**location(p,token),'dictionary':domain,'expression':' '.join(v.text for v in source[:12])})
                if x in SINK and ts(t,i+1)=='(' and ts(t,i-1) not in ('fun','::'):
                    a=arguments(t,i+1)
                    for j,arg in enumerate(a):
                        name,expr=named(arg)
                        if name not in NAMED_SINK and (name is not None or j!=0):
                            continue
                        if expr and expr[0].kind in ('string','template') and ARABIC(template_display.get(expr[0].offset,expr[0].text)):
                            review=(len(expr)!=1 or expr[0].kind=='template' or function_counts[x]>1)
                            raw.append({**location(p,expr[0]),'sink':x,'key':expr[0].text,'status':'review' if review else 'missing'})
                if x=='contentDescription' and ts(t,i+1)=='=' and i+2<len(t) and t[i+2].kind in ('string','template') and ARABIC(template_display.get(t[i+2].offset,t[i+2].text)):
                    if not any(a.get('line')==location(p,t[i+2])['line'] and a.get('file')==str(p.relative_to(root)) and a['key']==t[i+2].text for a in raw[-3:]):
                        raw.append({**location(p,t[i+2]),'sink':'contentDescription','key':t[i+2].text,'status':'review' if t[i+2].kind=='template' or ts(t,i+3)=='+' else 'missing'})
    return {
        'files':len(files), 'lookups':rows, 'rawDisplay':raw, 'dynamic':dynamic,
        'summary':{
            'lookupSites':len(rows),'distinctKeys':len({(r['dictionary'],r['key']) for r in rows}),
            'missingLookups':sum(r['status']=='missing' for r in rows),'rawMissing':sum(r['status']=='missing' for r in raw),
            'rawReview':sum(r['status']=='review' for r in raw),'dynamicUnresolved':len(dynamic),
        },
    }


def main():
    ap=argparse.ArgumentParser(description=__doc__)
    ap.add_argument('--root',type=pathlib.Path,default=pathlib.Path(__file__).resolve().parent.parent)
    ap.add_argument('--check',action='store_true')
    ap.add_argument('--summary',action='store_true')
    args=ap.parse_args()
    r=report(args.root.resolve())
    print(json.dumps(r['summary'] if args.summary else r,ensure_ascii=False,indent=2))
    if args.check:
        if r['summary']['missingLookups'] or r['summary']['rawMissing']:
            return 1
        if r['summary']['rawReview']:
            return 2
    return 0


if __name__=='__main__':
    sys.exit(main())
