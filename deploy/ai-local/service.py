"""Loopback-only stateless inference over caller-supplied authorized candidates. No document storage."""
import base64,hashlib,io,json,math,subprocess,threading,uuid
from collections import OrderedDict
from pathlib import Path
import numpy as np
import onnxruntime as ort
ort.disable_telemetry_events()
from tokenizers import Tokenizer
from PIL import Image
from fastapi import FastAPI,HTTPException,Request
from pydantic import BaseModel,Field

ROOT=Path(__file__).resolve().parents[2]/'.local'/'ai-local'/'models'
MANIFEST=json.loads((Path(__file__).parent/'models.json').read_text(encoding='utf-8'))
Image.MAX_IMAGE_PIXELS=8_000_000
app=FastAPI(docs_url=None,redoc_url=None,openapi_url=None)
gate=threading.BoundedSemaphore(1)
models={};cache=OrderedDict()
from vector_store import VectorStore
vector_store=VectorStore(Path(__file__).resolve().parents[2]/'.local'/'ai-local'/'index',MANIFEST['embedding']['revision']+':meanpool-l2-384-max128-v1')
class Passage(BaseModel):
 id:str=Field(min_length=1,max_length=200)
 title:str=Field(max_length=100)
 text:str=Field(min_length=1,max_length=1200)
class Rank(BaseModel):
 namespace:str=Field(min_length=1,max_length=200)
 question:str=Field(min_length=1,max_length=2000)
 passages:list[Passage]=Field(max_length=4000)
class Ocr(BaseModel):
 image:str=Field(max_length=3_000_000)

@app.middleware('http')
async def bounds(request:Request,call_next):
 from starlette.responses import JSONResponse
 if request.client is None or request.client.host not in ('127.0.0.1','::1'):return JSONResponse({'detail':'LOCAL_ONLY'},403)
 body=bytearray()
 async for block in request.stream():
  if len(body)+len(block)>8*1024*1024:return JSONResponse({'detail':'BODY_LIMIT'},413)
  body.extend(block)
 request._body=bytes(body)
 return await call_next(request)

def load(role):
 if role in models:return models[role]
 directory=ROOT/role
 try:
  disk=json.loads((directory/'manifest.json').read_text(encoding='utf-8'))
  if any(disk.get(k)!=v for k,v in MANIFEST[role].items()):raise ValueError('revision')
  for file,digest in disk['sha256'].items():
   if file not in ('model.onnx','tokenizer.json'):raise ValueError('file')
   h=hashlib.sha256()
   with (directory/file).open('rb') as stream:
    for block in iter(lambda:stream.read(1024*1024),b''):h.update(block)
   if h.hexdigest()!=digest:raise ValueError('hash')
  options=ort.SessionOptions();options.intra_op_num_threads=2;options.inter_op_num_threads=1
  options.enable_mem_pattern=False
  session=ort.InferenceSession(str(directory/'model.onnx'),sess_options=options,providers=['CPUExecutionProvider'])
  tokenizer=Tokenizer.from_file(str(directory/'tokenizer.json'))
  pad='<pad>' if tokenizer.token_to_id('<pad>') is not None else '[PAD]'
  tokenizer.enable_padding(pad_id=tokenizer.token_to_id(pad),pad_token=pad)
  tokenizer.enable_truncation(max_length=128 if role=='embedding' else 256)
  models[role]=(session,tokenizer);return models[role]
 except Exception:raise HTTPException(503,'LOCAL_MODEL_UNAVAILABLE') from None

def run(role,texts):
 session,tokenizer=load(role);encoded=tokenizer.encode_batch(texts)
 arrays={'input_ids':np.array([x.ids for x in encoded],dtype=np.int64),'attention_mask':np.array([x.attention_mask for x in encoded],dtype=np.int64),'token_type_ids':np.array([x.type_ids for x in encoded],dtype=np.int64)}
 values=session.run(None,{item.name:arrays[item.name] for item in session.get_inputs()})[0]
 if role=='embedding':
  if values.ndim==3:
   mask=arrays['attention_mask'][...,None];values=(values*mask).sum(axis=1)/np.maximum(mask.sum(axis=1),1)
  if values.ndim!=2 or values.shape[1]!=384 or not np.isfinite(values).all():raise HTTPException(503,'VECTOR_SHAPE')
  values=values/np.maximum(np.linalg.norm(values,axis=1,keepdims=True),1e-12)
  return values.astype(np.float32)
 if values.shape!=(len(texts),1) or not np.isfinite(values).all():raise HTTPException(503,'RERANK_SHAPE')
 return values[:,0]

def dense(namespace,passages):
 vectors=[None]*len(passages);missing=[]
 for i,p in enumerate(passages):
  key=hashlib.sha256((namespace+'\0'+p.id+'\0'+p.title+'\0'+p.text).encode()).digest()
  if key in cache:vectors[i]=cache[key];cache.move_to_end(key)
  else:
   stored=vector_store.get(namespace,key)
   if stored is not None:vectors[i]=stored;cache[key]=stored
   else:missing.append((i,key,p))
 for start in range(0,len(missing),16):
  batch=missing[start:start+16];encoded=run('embedding',[p.title+' '+p.text for _,_,p in batch])
  for (index,key,_),vector in zip(batch,encoded):
   vectors[index]=vector;cache[key]=vector;vector_store.put(namespace,key,vector)
   while len(cache)>4000:cache.popitem(last=False)
 while len(cache)>4000:cache.popitem(last=False)
 return np.stack(vectors)

@app.get('/health')
def health():
 return {'status':'UP','localOnly':True,'models':MANIFEST,'dimension':384,'loaded':sorted(models),'ocrImage':'local/wanfo-ai-ocr:20261120','vectorStore':vector_store.stats()}

@app.post('/rank')
def rank(command:Rank):
 if not gate.acquire(blocking=False):raise HTTPException(429,'LOCAL_BUSY')
 try:
  if len({p.id for p in command.passages})!=len(command.passages):raise HTTPException(422,'DUPLICATE_ID')
  if not command.passages:return {'models':MANIFEST,'dimension':384,'hits':[]}
  query=run('embedding',[command.question])[0];vectors=dense(command.namespace,command.passages)
  scores=vectors@query
  candidates=sorted(range(len(scores)),key=lambda i:(-float(scores[i]),command.passages[i].id))[:40]
  # Cut off unrelated dense candidates; similarity is not answer confidence.
  candidates=[i for i in candidates if float(scores[i])>=0.2]
  if not candidates:return {'models':MANIFEST,'dimension':384,'hits':[]}
  reranked=[]
  for start in range(0,len(candidates),8):
   batch=candidates[start:start+8];logits=run('reranker',[(command.question,command.passages[i].title+' '+command.passages[i].text) for i in batch])
   reranked.extend((i,float(score)) for i,score in zip(batch,logits))
  reranked=[item for item in reranked if item[1]>=0]
  reranked.sort(key=lambda x:(-x[1],command.passages[x[0]].id))
  return {'models':MANIFEST,'dimension':384,'hits':[{'id':command.passages[i].id,'cosine':float(scores[i]),'rerank':score} for i,score in reranked],'notice':'Local CPU quantized models; embedding text limited to128 tokens, reranking to256. Scores are relevance, not confidence.'}
 finally:gate.release()

@app.post('/ocr')
def ocr(command:Ocr):
 if not gate.acquire(blocking=False):raise HTTPException(429,'LOCAL_BUSY')
 try:
  job='wanfo-ai-ocr-'+uuid.uuid4().hex
  try:
   raw=base64.b64decode(command.image,validate=True)
   if not 0<len(raw)<=2*1024*1024:raise ValueError('size')
   with Image.open(io.BytesIO(raw)) as image:
    if image.format not in ('PNG','JPEG') or image.width*image.height>8_000_000:raise ValueError('image')
    image.verify()
   completed=subprocess.run(['docker','run','--name',job,'--log-driver=none','--rm','-i','--network','none','--read-only','--cpus=1','--memory=256m','--pids-limit=64','local/wanfo-ai-ocr:20261120','stdin','stdout','-l','chi_sim+eng','--psm','3'],input=raw,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,timeout=25,check=True)
   text=completed.stdout.decode('utf-8')
   if len(text)>20000:raise ValueError('text')
   return {'text':text,'engine':'tesseract-chi_sim+eng','page':1,'notice':'OCR can misrecognize characters; review before saving. Source image is not retained.'}
  except Exception:raise HTTPException(422,'OCR_UNAVAILABLE_OR_INVALID_IMAGE') from None
  finally:
   try:subprocess.run(['docker','rm','-f',job],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=5)
   except Exception:pass
 finally:gate.release()

class PdfOcr(BaseModel):
 pdf:str=Field(max_length=3_000_000)
 pages:list[int]=Field(min_length=1,max_length=10)

@app.post('/ocr-pdf')
def ocr_pdf(command:PdfOcr):
 if not gate.acquire(blocking=False):raise HTTPException(429,'LOCAL_BUSY')
 job='wanfo-ai-ocr-'+uuid.uuid4().hex
 try:
  if len(set(command.pages))!=len(command.pages) or any(not 1<=p<=50 for p in command.pages):raise ValueError('pages')
  raw=base64.b64decode(command.pdf,validate=True)
  if not 0<len(raw)<=2*1024*1024:raise ValueError('size')
  result=subprocess.run(['docker','run','--name',job,'--log-driver=none','--rm','-i','--network','none','--read-only','--cap-drop=ALL','--security-opt=no-new-privileges','--cpus=1','--memory=384m','--pids-limit=64','--tmpfs','/tmp:rw,noexec,nosuid,size=64m,mode=1777','--entrypoint','timeout','local/wanfo-ai-ocr:20261120','--signal=TERM','--kill-after=2s','70s','python3','/opt/pdf_ocr_worker.py'],input=json.dumps(command.model_dump()).encode(),stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,timeout=75,check=True)
  if len(result.stdout)>512*1024:raise ValueError('output')
  return json.loads(result.stdout)
 except Exception:raise HTTPException(422,'PDF_OCR_UNAVAILABLE_OR_INVALID_DOCUMENT') from None
 finally:
  try:subprocess.run(['docker','rm','-f',job],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=5)
  except Exception:pass
  gate.release()

if __name__=='__main__':
 import uvicorn
 load('embedding');load('reranker')
 uvicorn.run(app,host='127.0.0.1',port=19216,access_log=False,log_level='warning')
