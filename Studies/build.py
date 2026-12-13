"""Create a standalone, offline HTML copy with no dependencies."""
from pathlib import Path
from base64 import b64encode
import re
root=Path(__file__).resolve().parent
doc=(root/'index.html').read_text()
style=(root/'cove.css').read_text()
for file in (root/'assets').glob('*.woff2'):
    style=style.replace('url(assets/'+file.name+')','url(data:font/woff2;base64,'+b64encode(file.read_bytes()).decode()+')')
doc=doc.replace('<link rel="stylesheet" href="cove.css">','<style>'+style+'</style>')
doc=re.sub('<script src="([^"]+)"></script>',lambda m: '<script>\n'+(root/m[1]).read_text()+'\n</script>',doc)
credits='\n'.join(p.read_text() for p in sorted((root/'assets').glob('*LICENSE.txt')))
doc=doc.replace('</html>','<!--\n'+credits.replace('--','—')+'-->\n</html>')
(root.parent/'Cove.html').write_text(doc)
