#!/usr/bin/env python3
"""從 /tmp/hosts.txt 與 /tmp/easylist.txt 產生 assets/ad_hosts.txt 與 assets/generic_adblock.js"""
import os, re

base = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
assets = os.path.join(base, 'assets')

dom = set()
for line in open('/tmp/hosts.txt', encoding='utf-8', errors='ignore'):
    line = line.strip()
    if not line or line.startswith('#'):
        continue
    parts = line.split()
    if len(parts) >= 2 and parts[0] in ('0.0.0.0', '127.0.0.1'):
        d = parts[1].strip().lower()
        if d in ('0.0.0.0', '127.0.0.1', 'localhost', 'localhost.localdomain',
                 'broadcasthost', 'ip6-localhost', 'ip6-loopback', 'ip6-localnet',
                 'ip6-mcastprefix', 'ip6-allnodes', 'ip6-allrouters'):
            continue
        if re.match(r'^[a-z0-9][a-z0-9.\-]*\.[a-z0-9\-]+$', d):
            dom.add(d)
dom = sorted(dom)
open(os.path.join(assets, 'ad_hosts.txt'), 'w', encoding='utf-8').write('\n'.join(dom) + '\n')

bad_sub = [':has(', ':not(', ':xpath', ':style(', ':remove(', ':upward(',
           ':matches-css', ':nth-', ':where(', ':is(', ':scope', '+js(',
           ':matches-attr', ':matches-path', ':matches-media', ':watch-attr',
           ':others(', ':if(', ':if-not(']
sels = []
for line in open('/tmp/easylist.txt', encoding='utf-8', errors='ignore'):
    line = line.rstrip('\n')
    if not line.startswith('##'):
        continue
    sel = line[2:].strip()
    if not sel or any(b in sel for b in bad_sub):
        continue
    if sel.startswith('^') or sel.startswith('+') or sel.startswith('['):
        continue
    if '##' in sel or '#@#' in sel or '$$' in sel or '$' in sel:
        continue
    sels.append(sel)
seen, out = set(), []
for s in sels:
    if s in seen:
        continue
    seen.add(s)
    out.append(s)
css = ','.join(out) + '{display:none!important}'
js = ("(function(){\n"
      "  if (window.__dshGenericAdblock) return;\n"
      "  window.__dshGenericAdblock = true;\n"
      "  function inject(){\n"
      "    try{\n"
      "      if (document.getElementById('dsh-generic-adblock-css')) return;\n"
      "      var st=document.createElement('style');\n"
      "      st.id='dsh-generic-adblock-css';\n"
      "      st.textContent=" + '"' + css.replace('\\', '\\\\').replace('"', '\\"') + '"' + ";\n"
      "      (document.head||document.documentElement).appendChild(st);\n"
      "    }catch(e){}\n"
      "  }\n"
      "  inject();\n"
      "  setInterval(inject, 500);\n"
      "})();\n")
open(os.path.join(assets, 'generic_adblock.js'), 'w', encoding='utf-8').write(js)
print('hosts:', len(dom), 'selectors:', len(out))
