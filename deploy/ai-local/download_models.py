"""Pinned public model downloads with bounded range retries and publisher SHA-256 verification."""
import hashlib,json,os,urllib.request
from pathlib import Path
HERE=Path(__file__).resolve().parent
ROOT=HERE.parent.parent/'.local'/'ai-local'/'models'
manifest=json.loads((HERE/'models.json').read_text(encoding='utf-8'))
def digest(path):
 h=hashlib.sha256()
 with path.open('rb') as source:
  for block in iter(lambda:source.read(1024*1024),b''):h.update(block)
 return h.hexdigest()
for role,model in manifest.items():
 directory=ROOT/role;directory.mkdir(parents=True,exist_ok=True);hashes={}
 for remote,local in [(model['file'],'model.onnx'),('tokenizer.json','tokenizer.json')]:
  target=directory/local;expected=model['files'][remote];part=target.with_suffix(target.suffix+'.part')
  if target.exists() and (target.stat().st_size!=expected['size'] or digest(target)!=expected['sha256']):os.replace(target,part)
  if not target.exists():
   for attempt in range(50):
    offset=part.stat().st_size if part.exists() else 0
    if offset==expected['size']:break
    if offset>expected['size']:raise ValueError('Oversized partial file')
    end=min(offset+8*1024*1024-1,expected['size']-1)
    url='https://huggingface.co/'+model['repository']+'/resolve/'+model['revision']+'/'+remote+'?download=true&range_start='+str(offset)
    request=urllib.request.Request(url,headers={'Range':f'bytes={offset}-{end}','Accept-Encoding':'identity'})
    try:
     with urllib.request.urlopen(request,timeout=45) as source:
      if source.status==206:
       if not source.headers.get('Content-Range','').startswith(f'bytes {offset}-'):raise ValueError('Unexpected range')
      elif source.status==200 and offset==0:pass
      else:raise ValueError('Server did not honor bounded resume')
      received=0
      with part.open('ab') as sink:
       while True:
        block=source.read(65536)
        if not block:break
        if offset+received+len(block)>expected['size']:raise ValueError('Downloaded file too large')
        sink.write(block);sink.flush();received+=len(block)
      print(role,local,offset+received,'/',expected['size'],flush=True)
      if received==0:raise ValueError('Empty download')
    except (TimeoutError,OSError):print(role,local,'network interrupted, preserving verified-length partial',flush=True)
   if not part.exists() or part.stat().st_size!=expected['size'] or digest(part)!=expected['sha256']:raise ValueError('Download incomplete or publisher SHA-256 mismatch; model not enabled')
   os.replace(part,target)
  if digest(target)!=expected['sha256']:raise ValueError('Publisher SHA-256 mismatch')
  hashes[local]=expected['sha256']
 (directory/'manifest.json').write_text(json.dumps({**model,'sha256':hashes},indent=2),encoding='utf-8')
 print(role,model['revision'],'verified',flush=True)
