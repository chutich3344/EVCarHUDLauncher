from playwright.sync_api import sync_playwright
from pathlib import Path
import json
with sync_playwright() as pl:
 b=pl.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox'])
 p=b.new_page(viewport={'width':800,'height':480})
 p.set_default_timeout(4000)
 errs=[]
 p.on('pageerror',lambda e:errs.append(str(e)))
 p.on('console',lambda m:print('console',m.text[:130]) if m.type=='error' else None)
 p.add_init_script('''window.logs=[];window.Box={send:(...a)=>logs.push(a),save:a=>window.saved=a,restore:()=>'{}',panes:a=>window.slots=JSON.parse(a)}''')
 p.goto(Path('app/src/main/assets/dashboard.html').resolve().as_uri())
 def shot(n):
  p.wait_for_timeout(130)
  if errs:print('ERR',errs)
  p.screenshot(path=n+'.png')
 def hit(s):
  p.locator(s).first.click()
  p.wait_for_timeout(50)
  if errs:print(errs)
 shot('first')
 print('Slot',p.evaluate('slots'))
 p.evaluate("""catalog([{id:'com.waze/Main',name:'Waze Mod'},{id:'com.youtube/Main',name:'YouTube'},{id:'com.spotify/Main',name:'Spotify'}]);window.live={src:'Waze',speed:58,limit:60,turn:'Rẽ phải',meters:200,street:'Mai Chí Thọ',lanes:[[4,0],[1,1],[16,16]],eta:'17:50',title:'Camera đèn đỏ',sign:3,distance:240,cpu:'42.2',os:'14',ram:'4.3/8 GB',gps:true,waze:3,media:{tracks:['<b>USB'],index:0,playing:true,title:'X',vol:'2/15',mode:'usb',pos:100,len:2000}};updateBox(live)""")
 shot('waze')
 hit('[data-nav=modes]');hit('[data-view=dual-native]');shot('native')
 hit('#pair');hit('#qbBall');shot('qb');hit('[data-action=qb-close]')
 hit('[data-nav=modes]');hit('[data-view=dual-web]');shot('dual')
 assert len(p.evaluate('slots'))==2
 r=p.locator('#splitDivider').bounding_box()
 p.mouse.move(r['x']+8,r['y']+90);p.mouse.down();p.mouse.move(292,240,steps=6);p.mouse.up();p.wait_for_timeout(350)
 assert p.evaluate('slots[0].w') < .39
 hit('#topSwapBtn')
 assert p.evaluate('slots[0].id')=='webgm'
 print('web',p.evaluate('slots'))
 hit('[data-nav=settings]');shot('settings')
 for cat in ['wheel','quickball','home-dock','alert-src']:hit('[data-cat='+cat+']');shot(cat)
 hit('[data-opt=opt2]');hit('[data-nav=home]');shot('opt2')
 hit('[data-action=open-app-picker][data-target=home]');shot('picker')
 hit('[data-action=pick-box-app][data-id="com.waze/Main"]')
 assert p.evaluate("logs.at(-1)")==['widgets','com.waze/Main','']
 p.set_viewport_size({'width':462,'height':540})
 p.evaluate("splitMode('widgets','com.waze/Main')")
 shot('panel')
 assert p.locator('.right-widgets-col > *').count()==2 and not p.locator('.main-stage-card').count()
 assert p.locator('.menu-rail-wrap').is_hidden()
 p.evaluate("splitMode('retry','com.waze/Main')")
 assert not p.locator('#splitWrap').count()
 hit('[data-action=retry]')
 p.evaluate("splitMode('','')")
 p.set_viewport_size({'width':800,'height':480})
 hit('[data-action=launch]')
 for nav in ['lunar','music','weather']:hit('[data-nav='+nav+']');shot(nav)
 p.evaluate("""live.weather={temp:31,desc:'Ít mây',hum:60,wind:12,aqi:55,days:Array(7).fill({day:'2026-12-27',high:36,low:28,rain:36,desc:'Nắng'})};updateBox(live)""")
 shot('forecast')
 print('logs',p.evaluate('logs'),errs)
 assert p.evaluate('logs[0]')==['launch','com.waze/Main','com.youtube/Main']
 p.set_viewport_size({'width':1280,'height':560})
 hit('[data-nav=home]');shot('wide')
 hit('[data-nav=settings]');hit('[data-cat=wheel]');hit('[data-dir=next]');p.wait_for_timeout(550)
 assert ['media','next',''] in p.evaluate('logs')
 assert not errs
 b.close()
