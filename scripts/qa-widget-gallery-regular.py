#!/usr/bin/env python3
"""Regular debug WidgetGalleryActivity regression. Synthetic, offline emulator ONLY.
Before use: install matching debug APK and grant its widget-bind permission on the
dedicated emulator. Never run against a physical device, production app, or real profile.
"""
import argparse, re, subprocess, time, xml.etree.ElementTree as ET
from pathlib import Path

p=argparse.ArgumentParser()
p.add_argument('--adb',required=True)
p.add_argument('--serial',required=True)
p.add_argument('--expected-avd',required=True)
p.add_argument('--out',required=True,type=Path)
p.add_argument('--synthetic-qa',action='store_true',required=True)
args=p.parse_args()
assert re.fullmatch(r'emulator-\d+',args.serial),'Emulator only'
assert not args.out.exists(),'Use a new evidence directory'
APP='eg.rafeeq.app'
def adb(*a):return subprocess.check_output([args.adb,'-s',args.serial,*a],timeout=30)
def tx(*a):return adb(*a).decode('utf-8',errors='replace')
assert args.expected_avd in tx('emu','avd','name').splitlines(),'Wrong QA emulator'
for setting in ('wifi_on','mobile_data'):
 assert tx('shell','settings','get','global',setting).strip()=='0','Offline QA only'
assert tx('shell','settings','get','system','font_scale').strip() in ('1.0','1','null'),'Normal font scale expected'
args.out.mkdir(parents=True)
def ui():
 tx('shell','uiautomator','dump','/data/local/tmp/rafeeq-gallery-qa.xml')
 raw=adb('exec-out','cat','/data/local/tmp/rafeeq-gallery-qa.xml')
 return ET.fromstring(raw),raw
def rect(n):return tuple(map(int,re.findall(r'\d+',n.attrib['bounds'])))
def tap(n):
 x1,y1,x2,y2=rect(n);assert x2>x1 and y2>y1
 tx('shell','input','tap',str((x1+x2)//2),str((y1+y2)//2))
def current_logs():
 return [l for l in tx('logcat','-d','-s','RafeeqWidgetQA:I','*:S').splitlines() if 'RafeeqWidgetQA: prayer ' in l or 'RafeeqWidgetQA: prayer id=' in l]
def select(label):
 for _ in range(12):
  tree,_=ui()
  buttons=[n for n in tree.iter('node') if n.get('package')==APP and n.get('class')=='android.widget.Button' and n.get('text')==label]
  if buttons:
   tap(buttons[0]);return
  scroll=next(n for n in tree.iter('node') if n.get('package')==APP and n.get('scrollable')=='true')
  x1,y1,x2,y2=rect(scroll)
  tx('shell','input','swipe',str((x1+x2)//2),str(y1+(y2-y1)*8//10),str((x1+x2)//2),str(y1+(y2-y1)*2//10),'350')
  time.sleep(.6)
 raise AssertionError('Prayer size button not visible')
def capture(label,w,h,expected_layout,tag):
 prior=current_logs()
 select(label)
 for _ in range(12):
  time.sleep(.5)
  lines=current_logs()
  fresh=[l for l in lines if l not in prior]
  matching=[l for l in fresh if f'options={w}x{h}..{w}x{h}' in l and f'receivedLayout={expected_layout}' in l]
  if matching:break
 assert matching,('Missing fresh exact options/layout',fresh[-20:])
 line=matching[-1]
 assert f'sizes=[{w}.0x{h}.0]' in line,'Missing singleton exact SizeF'
 assert 'hostPaddingPx=0,0,0,0' in line
 root=re.search(r'rootPx=(\d+)x(\d+)',line);assert root
 geometry=next(l for l in fresh if f'expected={w}x{h}dp actual=' in l)
 actual=re.search(r'actual=([0-9.]+)x([0-9.]+)dp',geometry);assert actual
 assert abs(float(actual[1])-w)<1 and abs(float(actual[2])-h)<1
 tree,raw=ui()
 label_node=next(n for n in tree.iter('node') if (n.get('resource-id') or '').endswith(':id/widget_next_label'))
 assert label_node.get('text')
 if h==40:
  assert 'labelMaxLines=1' in line
  for widget in ('widget_next_label','widget_countdown','widget_next_time'):
   records=[l for l in fresh if f'prayer {widget} text=' in l]
   assert records,widget
   record=records[-1]
   assert 'lines=1 ellipsis=0' in record and 'internalClip=false' in record,record
   match=re.search(r'textEnd=(\d+)/(\d+)',record);assert match and match[1]==match[2],record
 (args.out/(tag+'.xml')).write_bytes(raw)
 (args.out/(tag+'.png')).write_bytes(adb('exec-out','screencap','-p'))
 (args.out/(tag+'.log')).write_text('\n'.join(fresh),encoding='utf8')
 print('PASS',line,flush=True)
 return int(re.search(r'prayer id=(\d+)',line)[1])

tx('shell','am','force-stop',APP)
try:
 tx('shell','am','start','-W','-n',APP+'/.debug.WidgetGalleryActivity') # no matrix extras
 time.sleep(1.5)
 before=capture('4×2',250,110,'rafeeq_widget_prayer_4x2_compact','01-4x2')
 after=capture('4×1',250,40,'rafeeq_widget_prayer_4x1','02-4x1')
 back=capture('4×2',250,110,'rafeeq_widget_prayer_4x2_compact','03-4x2-return')
 assert before==after==back,'The regular gallery must resize the same widget ID'
 print('PASS same host ID, exact content sizes, actual short-row resource and no text clipping',flush=True)
finally:
 tx('shell','input','keyevent','BACK')
