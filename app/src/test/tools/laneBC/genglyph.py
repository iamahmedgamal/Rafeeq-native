import re,json
src=open('/tmp/leg/AvatarSvg.jsx').read().split('\n')[4:352]
cases={};cur=None;stack=[{}]
tag=re.compile(r'<(/?)(g|circle|ellipse|polygon|path|rect|line)\b([^>]*?)(/?)>',re.S)
attr=re.compile(r'([a-zA-Z]+)=(?:"([^"]*)"|\{(fg|accent)\})')
body='\n'.join(src)
# split by case
parts=re.split(r"\n\s*case '([a-z_0-9]+)':",'\n'+body)
for i in range(1,len(parts),2):
    name=parts[i]; txt=parts[i+1]; prims=[]; st=[{}]
    for m in tag.finditer(txt):
        close,t,a,selfc=m.groups()
        if t=='g':
            if close: st.pop()
            else:
                at={k:(v if v else '@'+r) for k,v,r in attr.findall(a)}
                if selfc: continue
                st.append({**st[-1],**at})
            continue
        at={k:(v if v else '@'+r) for k,v,r in attr.findall(a)}
        prims.append({'t':t,**{**st[-1],**at}})
    cases[name]=prims
json.dump(cases,open('glyphs.json','w'),ensure_ascii=False)
print(len(cases),sum(len(v) for v in cases.values()),set(k for v in cases.values() for p in v for k in p))
