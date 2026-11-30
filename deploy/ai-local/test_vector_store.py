import hashlib,sqlite3,tempfile,time,unittest
from pathlib import Path
import numpy as np
from vector_store import VectorStore
class VectorStoreTest(unittest.TestCase):
 def setUp(self):self.temp=tempfile.TemporaryDirectory();self.directory=Path(self.temp.name);self.vector=(np.ones(384,dtype=np.float32)/np.sqrt(384)).astype(np.float32);self.key=hashlib.sha256(b'synthetic passage').digest();self.stores=[]
 def store(self,revision='test-model:384',**kwargs):
  value=VectorStore(self.directory,revision,**kwargs);self.stores.append(value);return value
 def tearDown(self):
  for store in self.stores:
   try:store.close()
   except sqlite3.ProgrammingError:pass
  self.temp.cleanup()
 def test_restart_recovers_same_vector(self):
  original=self.store();original.put('actor-a',self.key,self.vector);original.close();other=self.store();np.testing.assert_array_equal(self.vector,other.get('actor-a',self.key));self.assertEqual(1,other.stats()['persistentHits'])
 def test_owner_revision_and_content_changes_do_not_reuse_vector(self):
  original=self.store();original.put('actor-a',self.key,self.vector);self.assertIsNone(original.get('actor-b',self.key));self.assertIsNone(original.get('actor-a',hashlib.sha256(b'new revision text').digest()));self.assertIsNone(self.store('new-model:384').get('actor-a',self.key))
 def test_ciphertext_tampering_is_not_used(self):
  original=self.store();original.put('actor-a',self.key,self.vector);original.db.execute("UPDATE vectors SET v=zeroblob(1600)");original.db.commit();self.assertIsNone(original.get('actor-a',self.key));self.assertEqual(1,original.stats()['corruptEntries'])
 def test_no_plaintext_vector_or_material_on_disk(self):
  original=self.store();original.put('actor-a',self.key,self.vector);original.db.execute('PRAGMA wal_checkpoint(TRUNCATE)');data=(self.directory/'vectors.sqlite3').read_bytes();self.assertNotIn(self.vector.tobytes(),data);self.assertNotIn(b'synthetic passage',data)
 def test_capacity_and_ttl_are_bounded(self):
  original=self.store(capacity=2,retention_seconds=30)
  for i in range(4):original.put('actor-a',bytes([i])*32,self.vector)
  self.assertEqual(2,original.stats()['entries']);original.db.execute('UPDATE vectors SET last_seen=0');original.db.commit();self.assertIsNone(original.get('actor-a',bytes([3])*32));original.prune();self.assertEqual(0,original.stats()['entries'])
 def test_wrong_dimensions_and_nonfinite_vectors_rejected(self):
  original=self.store()
  for vector in [np.ones(768),np.full(384,np.nan),np.ones(384)]:
   with self.assertRaises(ValueError):original.put('actor-a',self.key,vector)
 def test_missing_key_fails_closed_without_regeneration(self):
  original=self.store();original.put('actor-a',self.key,self.vector);original.close();(self.directory/'vectors.key').rename(self.directory/'held.key')
  with self.assertRaises(RuntimeError):self.store()
if __name__=='__main__':unittest.main()
