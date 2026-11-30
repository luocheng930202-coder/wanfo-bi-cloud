"""One bounded PDF job, in a networkless read-only container with ephemeral /tmp."""
import base64,json,subprocess,sys,tempfile
from pathlib import Path
try:
 raw=sys.stdin.buffer.read(3_000_001)
 if len(raw)>3_000_000:raise ValueError('input')
 command=json.loads(raw);data=base64.b64decode(command['pdf'],validate=True);pages=command['pages']
 if not 0<len(data)<=2*1024*1024 or not 1<=len(pages)<=10 or len(set(pages))!=len(pages) or any(type(p)!=int or not 1<=p<=50 for p in pages):raise ValueError('limits')
 with tempfile.TemporaryDirectory(prefix='pdf-ocr-') as directory:
  pdf=Path(directory)/'input.pdf';pdf.write_bytes(data)
  info=subprocess.run(['pdfinfo',str(pdf)],capture_output=True,timeout=5,check=True).stdout.decode('utf-8')
  metadata=dict(line.split(':',1) for line in info.splitlines() if ':' in line)
  count=int(metadata['Pages'].strip())
  if not 1<=count<=50 or not metadata['Encrypted'].strip().startswith('no') or max(pages)>count:raise ValueError('document')
  result=[];total=0
  for page in pages:
   prefix=Path(directory)/'page'
   subprocess.run(['pdftoppm','-f',str(page),'-l',str(page),'-singlefile','-scale-to','2400','-png',str(pdf),str(prefix)],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=12,check=True)
   image=prefix.with_suffix('.png')
   text=subprocess.run(['tesseract',str(image),'stdout','-l','chi_sim+eng','--psm','3'],stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,timeout=15,check=True).stdout.decode('utf-8')
   image.unlink();total+=len(text)
   if len(text)>20000 or total>100000:raise ValueError('text')
   result.append({'page':page,'text':text})
  sys.stdout.write(json.dumps({'pages':result,'engine':'tesseract-chi_sim+eng','physicalPages':count},ensure_ascii=False))
except Exception:
 sys.exit(2)
