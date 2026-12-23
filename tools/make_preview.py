#!/usr/bin/env python3
"""Builds one HTML file that shows the app in a browser: make_preview.py <out.html>"""
import base64, sys, pathlib, re
root = pathlib.Path(__file__).resolve().parent.parent
ui = root / "app/src/main/assets/ui"; voice = root / "app/src/main/assets/voice"
b64 = lambda p: base64.b64encode(p.read_bytes()).decode()
css = re.sub(r"url\((anek-\w+\.woff2)\)", lambda m: f"url(data:font/woff2;base64,{b64(ui / m[1])})", (ui / "style.css").read_text())
js = lambda p: p.read_text().replace("</script", "<\\/script")
inner = f"""<!doctype html><html lang="ne"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Suna app preview</title><meta name="claude:search" content="Clickable preview of Suna, an Android app that speaks wallet payments aloud in Nepali or English. Press a button to see and hear a sample payment arrive, then open history, settings and counter mode. Marigold yellow screen with a large black drum circle. Also called a payment speaker or soundbox app."><style>{css}</style></head>
<body><div id="app"></div><div id="layer"></div><div id="toast" role="status"></div>
<script>window.FIRST_RUN=true;window.PACKS={{ne:"{b64(voice / 'ne.pack')}",en:"{b64(voice / 'en.pack')}"}}</script>
<script>{js(root / 'tools/preview.js')}</script><script>{js(ui / 'strings.js')}</script><script>{js(ui / 'app.js')}</script>PANEL</body></html>"""
panel = """<style>
@media (min-width:900px){body{display:grid;grid-template-columns:390px 340px;gap:56px;justify-content:center;align-content:center;background:#E4E6EA}
#app,#layer{grid-column:1;grid-row:1}#app{height:min(800px,94vh);background:#fff;overflow:hidden;border-radius:30px;box-shadow:0 0 0 9px #16181D;transform:translateZ(0)}
#layer:not(:empty){height:min(800px,94vh);border-radius:30px;overflow:hidden;transform:translateZ(0);z-index:9}#toast{position:absolute}.scrim,.counter{position:absolute}
#panel{grid-column:2;grid-row:1;align-self:center}}
@media (max-width:899px){body{display:flex;flex-direction:column}#app{flex:1;min-height:0;height:auto}#panel{padding:10px 14px;border-top:3px solid #16181D;background:#E4E6EA}#panel h2{display:none}#panel p{font-size:13px;margin:0 0 6px}#panel p span{display:none}#panel div{display:flex;gap:8px}#panel .btn{min-height:46px;font-size:15px;padding:6px}}
#panel .btn{margin-top:10px}#panel p{margin:6px 0 14px}</style>
<aside id="panel"><h2>Try Suna in your browser</h2><p>These are sample payments with invented names.<span> Press a button to see and hear one arrive.</span></p><div>
<button class="btn" onclick="fakePayment(true,[50,120,500,1250,2575,15000,125750][Math.random()*7|0],['Sita Sharma','Ram Thapa','Asha Rai','Bikash Tamang'][Math.random()*4|0],'eSewa','esewa')">Receive money</button>
<button class="btn plain" style="background:#fff" onclick="fakePayment(false,[300,900,3400][Math.random()*3|0],'Himal Traders','Khalti','khalti')">Send money</button>
<button class="btn plain" style="background:#fff" onclick="closeLayer();step=0;draw()">First open</button></div></aside>"""
out = inner.replace("PANEL</body>", panel + "</body>")
pathlib.Path(sys.argv[1]).write_text(out); print(sys.argv[1], round(len(out) / 1e6, 1), "MB")
