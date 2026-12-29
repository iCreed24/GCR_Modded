"""Host regression of the exact Android SQLite DDL; not an Android integration test."""
import pathlib
import re
import sqlite3
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
SRC = ROOT / "app/src/main/java/com/simoneluconi/gccamera/storage/RollStore.kt"

class RollSchema(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(":memory:")
        self.db.execute("PRAGMA foreign_keys=ON")
        for ddl in re.findall(r'db.execSQL\("""(CREATE TABLE .*?)"""\)', SRC.read_text(), re.S):
            self.db.execute(ddl)
    def roll(self, ident):
        self.db.execute("INSERT INTO rolls(id,name,loaded_film,profile,manual_advance,started_at,active_key) VALUES(?,?,?,?,?,?,1)",
                        (ident,"test","Gold","custom",1,1))
    def frame(self, roll, number, ident, committed=0):
        self.db.execute("""INSERT INTO frames(id,roll_id,frame_no,path,volume,folder,taken_at,style,quality,committed,bytes)
                           VALUES(?,?,?,?,?,?,?,?,?,?,?)""",
                        (ident,roll,number,"/neg.jpg","external_primary","GC200",1,5,95,committed,100 if committed else 0))
    def test_capacity_and_unique_active(self):
        self.roll("r1")
        with self.assertRaises(sqlite3.IntegrityError): self.roll("r2")
        for i in range(1,37): self.frame("r1",i,str(i),1)
        with self.assertRaises(sqlite3.IntegrityError): self.frame("r1",37,"extra")
        with self.assertRaises(sqlite3.IntegrityError): self.frame("r1",36,"duplicate")
        self.db.execute("UPDATE rolls SET active_key=NULL,finished_at=2 WHERE id='r1'")
        self.roll("r2")
        self.assertEqual(36,self.db.execute("SELECT count(*) FROM frames WHERE roll_id='r1' AND committed=1").fetchone()[0])
    def test_pending_is_not_counted_and_foreign_key(self):
        self.roll("r1")
        self.frame("r1",1,"pending")
        self.assertEqual(0,self.db.execute("SELECT count(*) FROM frames WHERE committed=1").fetchone()[0])
        with self.assertRaises(sqlite3.IntegrityError): self.frame("nonexistent",1,"foreign")
        self.db.execute("UPDATE frames SET bytes=100,committed=1 WHERE id='pending'")
        self.db.execute("UPDATE frames SET output='content://test',output_bytes=110 WHERE id='pending'")
        self.assertEqual(1,self.db.execute("SELECT count(*) FROM frames WHERE committed=1 AND output_bytes>0").fetchone()[0])
        self.db.execute("UPDATE frames SET discarded=1 WHERE id='pending'")
        self.assertEqual("content://test",self.db.execute("SELECT output FROM frames WHERE id='pending'").fetchone()[0])
    def tearDown(self):
        self.db.close()
if __name__ == "__main__":
    unittest.main()
