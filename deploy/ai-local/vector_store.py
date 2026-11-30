"""Encrypted, bounded SQLite vector persistence. No text, titles, document IDs or global search API."""
import os,sqlite3,time,threading
from pathlib import Path
import numpy as np
from cryptography.hazmat.primitives.ciphers.aead import AESGCM

def dpapi(data,unprotect=False):
 import ctypes
 from ctypes import wintypes
 class Blob(ctypes.Structure):
  _fields_=[('size',wintypes.DWORD),('data',ctypes.POINTER(ctypes.c_ubyte))]
 buffer=(ctypes.c_ubyte*len(data)).from_buffer_copy(data)
 source=Blob(len(data),buffer);target=Blob()
 crypto=ctypes.WinDLL('crypt32',use_last_error=True)
 function=crypto.CryptUnprotectData if unprotect else crypto.CryptProtectData
 function.argtypes=[ctypes.POINTER(Blob),ctypes.c_void_p,ctypes.c_void_p,ctypes.c_void_p,ctypes.c_void_p,wintypes.DWORD,ctypes.POINTER(Blob)]
 function.restype=wintypes.BOOL
 if not function(ctypes.byref(source),None,None,None,None,1,ctypes.byref(target)):raise OSError('OS key protection failed')
 try:return ctypes.string_at(target.data,target.size)
 finally:
  free=ctypes.WinDLL('kernel32',use_last_error=True).LocalFree;free.argtypes=[ctypes.c_void_p];free.restype=ctypes.c_void_p;free(target.data)

def load_key(directory):
 path=directory/'vectors.key'
 if not path.exists():
  if (directory/'vectors.sqlite3').exists():raise RuntimeError('Vector key missing; restore matching key before opening index')
  key=os.urandom(32);wrapped=b'WIN1'+dpapi(key) if os.name=='nt' else b'POS1'+key
  descriptor=os.open(path,os.O_WRONLY|os.O_CREAT|os.O_EXCL,0o600)
  with os.fdopen(descriptor,'wb') as stream:stream.write(wrapped);stream.flush();os.fsync(stream.fileno())
 wrapped=path.read_bytes()
 if os.name=='nt' and wrapped.startswith(b'WIN1'):key=dpapi(wrapped[4:],True)
 elif os.name!='nt' and wrapped.startswith(b'POS1') and path.stat().st_mode&0o077==0:key=wrapped[4:]
 else:raise RuntimeError('Vector key protection mismatch')
 if len(key)!=32:raise RuntimeError('Invalid vector key')
 return key

class VectorStore:
 def __init__(self,directory,revision,capacity=50000,retention_seconds=30*86400):
  self.directory=Path(directory);self.directory.mkdir(parents=True,exist_ok=True)
  self.revision=revision;self.capacity=capacity;self.retention=retention_seconds;self.lock=threading.RLock();self.hits=0;self.misses=0;self.corrupt=0
  self.crypto=AESGCM(load_key(self.directory))
  self.db=sqlite3.connect(self.directory/'vectors.sqlite3',check_same_thread=False,timeout=5)
  self.db.execute('PRAGMA journal_mode=WAL');self.db.execute('PRAGMA synchronous=FULL');self.db.execute('PRAGMA secure_delete=ON')
  self.db.execute('CREATE TABLE IF NOT EXISTS metadata(k TEXT PRIMARY KEY,v BLOB NOT NULL)')
  self.db.execute('CREATE TABLE IF NOT EXISTS vectors(namespace TEXT NOT NULL,k BLOB NOT NULL,revision TEXT NOT NULL,v BLOB NOT NULL,last_seen INTEGER NOT NULL,PRIMARY KEY(namespace,k,revision))')
  self.db.execute('CREATE INDEX IF NOT EXISTS idx_vector_age ON vectors(last_seen)')
  row=self.db.execute("SELECT v FROM metadata WHERE k='keycheck'").fetchone()
  if row:
   value=row[0]
   if self.crypto.decrypt(value[:12],value[12:],b'vector-keycheck-v1')!=b'vector-keycheck-v1':raise RuntimeError('Vector key mismatch')
  else:
   nonce=os.urandom(12);self.db.execute("INSERT INTO metadata VALUES('keycheck',?)",(nonce+self.crypto.encrypt(nonce,b'vector-keycheck-v1',b'vector-keycheck-v1'),))
  self.db.commit();self.prune()
 def aad(self,namespace,key):return (self.revision+'\0'+namespace+'\0').encode()+key
 def get(self,namespace,key):
  with self.lock:
   row=self.db.execute('SELECT v,last_seen FROM vectors WHERE namespace=? AND k=? AND revision=?',(namespace,key,self.revision)).fetchone()
   if not row or row[1]<time.time()-self.retention:self.misses+=1;return None
   try:
    value=row[0];plain=self.crypto.decrypt(value[:12],value[12:],self.aad(namespace,key));vector=np.frombuffer(plain,dtype='<f4').copy()
    if vector.shape!=(384,) or not np.isfinite(vector).all() or abs(float(np.linalg.norm(vector))-1)>0.01:raise ValueError('shape')
   except Exception:self.corrupt+=1;self.misses+=1;return None
   self.db.execute('UPDATE vectors SET last_seen=? WHERE namespace=? AND k=? AND revision=?',(int(time.time()),namespace,key,self.revision));self.db.commit();self.hits+=1;return vector
 def put(self,namespace,key,vector):
  vector=np.asarray(vector,dtype='<f4')
  if vector.shape!=(384,) or not np.isfinite(vector).all() or abs(float(np.linalg.norm(vector))-1)>0.01:raise ValueError('Invalid vector')
  nonce=os.urandom(12);encrypted=nonce+self.crypto.encrypt(nonce,vector.tobytes(),self.aad(namespace,key))
  with self.lock:
   self.db.execute('INSERT OR REPLACE INTO vectors VALUES(?,?,?,?,?)',(namespace,key,self.revision,encrypted,int(time.time())));self.db.commit();self.prune()
 def prune(self):
  with self.lock:
   self.db.execute('DELETE FROM vectors WHERE last_seen < ?',(int(time.time()-self.retention),))
   excess=self.db.execute('SELECT MAX(COUNT(*)-?,0) FROM vectors',(self.capacity,)).fetchone()[0]
   if excess:self.db.execute('DELETE FROM vectors WHERE rowid IN (SELECT rowid FROM vectors ORDER BY last_seen,rowid LIMIT ?)',(excess,))
   self.db.commit()
 def stats(self):
  with self.lock:return {'kind':'encrypted-sqlite','dimension':384,'entries':self.db.execute('SELECT COUNT(*) FROM vectors').fetchone()[0],'capacity':self.capacity,'persistentHits':self.hits,'persistentMisses':self.misses,'corruptEntries':self.corrupt,'revision':self.revision,'retentionDays':self.retention/86400}
 def close(self):
  with self.lock:self.db.close()
