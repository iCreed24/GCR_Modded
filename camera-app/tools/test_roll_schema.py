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
    def test_lengths_and_v2_upgrade(self):
        self.roll("r")
        self.assertEqual(36,self.db.execute("SELECT capacity FROM rolls").fetchone()[0])
        for n in (12,24,36):
            self.db.execute("UPDATE rolls SET capacity=?",(n,))
        for n in (0,13,37):
            with self.assertRaises(sqlite3.IntegrityError):
                self.db.execute("UPDATE rolls SET capacity=?",(n,))
        self.db.execute("ALTER TABLE rolls DROP COLUMN print_options")
        self.db.execute("ALTER TABLE rolls DROP COLUMN capacity")
        self.db.execute("UPDATE rolls SET date_imprint=1, needs_advance=1")
        self.frame("r",12,"pending")
        for sql in re.findall(r'"(ALTER TABLE rolls ADD COLUMN (?:capacity|print_options) [^"]+)"',SRC.read_text()):
            self.db.execute(sql)
        self.assertEqual(0,self.db.execute("SELECT print_options FROM rolls").fetchone()[0])
        with self.assertRaises(sqlite3.IntegrityError):
            self.db.execute("UPDATE rolls SET print_options=1024")
        self.assertEqual((36,1,1,12,0),self.db.execute(
            "SELECT capacity,date_imprint,needs_advance,frame_no,committed FROM rolls JOIN frames ON rolls.id=roll_id").fetchone())

    def test_short_roll_boundaries_and_projection(self):
        src=SRC.read_text()
        trigger=re.search(r'"""(CREATE TRIGGER .*?)"""',src,re.S)[1]
        self.db.execute(trigger)
        columns=re.search(r'columns = """(.*?)"""',src,re.S)[1]
        for n in (12,24,36):
            rid=str(n)
            self.roll(rid)
            self.db.execute("UPDATE rolls SET capacity=?, print_options=1023 WHERE id=?",(n,rid))
            for i in range(1,n+1):
                self.frame(rid,i,rid+"-"+str(i),1)
            with self.assertRaises(sqlite3.IntegrityError):
                self.frame(rid,n+1,rid+"-extra")
            row=self.db.execute("SELECT "+columns+" FROM rolls r WHERE active_key=1").fetchone()
            self.assertEqual((n,0,0,0,n,1023),row[10:])
            self.db.execute("UPDATE rolls SET active_key=NULL,finished_at=2 WHERE id=?",(rid,))

    def test_first_print_cannot_be_replaced_or_attached_to_pending(self):
        self.roll("r")
        self.frame("r",1,"first",1)
        self.frame("r",2,"pending")
        where=re.search(r'fun markDeveloped.*?"(id=\? AND committed=1[^"]*)"',SRC.read_text(),re.S)[1]
        sql="UPDATE frames SET output=?,output_bytes=110 WHERE "+where
        self.assertEqual(0,self.db.execute(sql,("pending","pending")).rowcount)
        self.assertEqual(1,self.db.execute(sql,("original","first")).rowcount)
        self.assertEqual(0,self.db.execute(sql,("duplicate","first")).rowcount)
        self.assertEqual(("original",),self.db.execute("SELECT output FROM frames WHERE id='first'").fetchone())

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
    def test_imprint_defaults_and_migration(self):
        # Reconstruct schema 1 using the exact schema-2 DDL minus the added columns.
        old=sqlite3.connect(":memory:")
        old.execute("PRAGMA foreign_keys=ON")
        for ddl in re.findall(r'db.execSQL\("""(CREATE TABLE .*?)"""\)', SRC.read_text(), re.S):
            ddl= re.sub(r'^.*(?:print_options INTEGER.*|capacity INTEGER.*|date_imprint INTEGER.*|imprint_date TEXT),\n','',ddl,flags=re.M)
            old.execute(ddl)
        old.execute("INSERT INTO rolls(id,name,loaded_film,profile,manual_advance,started_at,active_key) VALUES('old','Old','Gold','custom',1,1,1)")
        old.execute("INSERT INTO frames(id,roll_id,frame_no,path,volume,folder,taken_at,style,quality,committed,bytes,output,output_bytes) VALUES('frame','old',1,'/neg.jpg','external_primary','GC200',1,5,95,1,100,'content://test',200)")
        for sql in re.findall(r'db.execSQL\("(ALTER TABLE .*?)"\)',SRC.read_text()):
            old.execute(sql)
        self.assertEqual((0,1),old.execute("SELECT date_imprint,active_key FROM rolls").fetchone())
        self.assertEqual((None,100,"content://test",200),old.execute("SELECT imprint_date,bytes,output,output_bytes FROM frames").fetchone())
        old.close()
        self.roll("r1")
        self.frame("r1",1,"f",1)
        self.assertEqual((0,),self.db.execute("SELECT date_imprint FROM rolls").fetchone())
        self.assertEqual((None,),self.db.execute("SELECT imprint_date FROM frames").fetchone())
        self.db.execute("UPDATE rolls SET date_imprint=1")
        self.db.execute("UPDATE frames SET imprint_date='26.12.29'")
        self.assertEqual(("26.12.29",),self.db.execute("SELECT imprint_date FROM frames").fetchone())
        with self.assertRaises(sqlite3.IntegrityError):self.db.execute("UPDATE rolls SET date_imprint=2")
    def test_finished_restore_atomic_and_active_untouched(self):
        self.roll("active")
        self.frame("active",1,"a",1)
        self.db.commit()
        def insert_roll(ident):
            self.db.execute("INSERT INTO rolls(id,name,loaded_film,profile,manual_advance,started_at,finished_at,date_imprint) VALUES(?,?,?,?,?,?,?,?)",
                            (ident,"Restored","Gold","custom",1,1,2,1))
        with self.db:
            insert_roll("restored")
            self.frame("restored",1,"r1",1)
            self.frame("restored",2,"r2",1)
            self.db.execute("UPDATE frames SET output='content://p',output_bytes=123,discarded=1 WHERE id='r1'")
        self.assertEqual(("active",),self.db.execute("SELECT id FROM rolls WHERE active_key=1").fetchone())
        self.assertEqual((2,1),self.db.execute("SELECT count(*),sum(output IS NOT NULL) FROM frames WHERE roll_id='restored'").fetchone())
        with self.assertRaises(sqlite3.IntegrityError):
            with self.db:
                insert_roll("failed")
                self.frame("failed",1,"unique",1)
                self.frame("failed",2,"r2",1)
        self.assertEqual((0,),self.db.execute("SELECT count(*) FROM rolls WHERE id='failed'").fetchone())
        self.assertEqual((0,),self.db.execute("SELECT count(*) FROM frames WHERE id='unique'").fetchone())
    def test_recovery_commit_accounts_one_frame_only(self):
        self.roll("r1")
        for i in range(1,36):self.frame("r1",i,str(i),1)
        self.frame("r1",36,"last")
        self.db.commit()
        self.assertEqual(35,self.db.execute("SELECT count(*) FROM frames WHERE committed=1").fetchone()[0])
        # Durable file recovery can set the prepared byte count before committing.
        with self.db:
            self.db.execute("UPDATE frames SET bytes=100 WHERE id='last' AND committed=0")
        self.assertEqual(35,self.db.execute("SELECT count(*) FROM frames WHERE committed=1").fetchone()[0])
        with self.db:
            self.db.execute("UPDATE frames SET committed=1 WHERE id='last' AND committed=0")
            self.db.execute("UPDATE rolls SET active_key=NULL,finished_at=2,needs_advance=0 WHERE id='r1'")
        self.assertEqual(36,self.db.execute("SELECT count(*) FROM frames WHERE committed=1").fetchone()[0])
        self.assertEqual(0,self.db.execute("UPDATE frames SET committed=1 WHERE id='last' AND committed=0").rowcount)
        self.assertEqual((None,2,0),self.db.execute("SELECT active_key,finished_at,needs_advance FROM rolls").fetchone())
    def tearDown(self):
        self.db.close()
if __name__ == "__main__":
    unittest.main()
