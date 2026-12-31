import hashlib
import math
import tempfile
import unittest
from pathlib import Path
import adapt_spectral_luts as spectral
import film_models as models
import pack_film_luts as pack

class ModelTests(unittest.TestCase):
    def test_all_models_reproduce_manifest(self):
        rows=pack.manifest()
        tables=[]
        for row in rows[59:65]:
            table=pack.pack_one(None,row)
            self.assertEqual(len(table),13**3*3)
            self.assertEqual(hashlib.sha256(table).hexdigest(),row[5])
            tables.append(table)
            if row[3]=="bw":
                self.assertTrue(all(table[i]==table[i+1]==table[i+2] for i in range(0,len(table),3)))
        self.assertEqual(len(set(tables)),6)
        self.assertEqual(len(rows),100)
        self.assertEqual(pack.asset_names(rows[:79])[-5:],["stocks-59-63.b64","stocks-64-69.b64","stocks-70-75.b64","stocks-76-81.b64","stocks-82-83.b64"])

    def test_packed_spectral_tables_match_manifest(self):
        import base64
        rows=pack.manifest()[65:79]
        self.assertEqual(len(rows),14)
        data=b"".join(base64.b64decode((pack.ASSETS/name).read_bytes()) for name in pack.asset_names(rows))
        self.assertEqual(len(data),14*pack.BYTES)
        for i,row in enumerate(rows):
            tab=data[i*pack.BYTES:(i+1)*pack.BYTES]
            self.assertEqual(pack.pack_one(None,row,packed={row[1]:tab}),tab)
            self.assertTrue(row[4].startswith("spectral:"))
        self.assertEqual(len({data[i*pack.BYTES:(i+1)*pack.BYTES] for i in range(14)}),14)

    def test_neutral_ramps(self):
        for key,*_ in models.MODELS:
            ramp=[models.grade(key,(i/255,)*3) for i in range(256)]
            for a,b in zip(ramp,ramp[1:]):
                self.assertTrue(all(x<=y+1e-9 for x,y in zip(a,b)),key)

    def test_spectral_encoding_and_interpolation(self):
        self.assertTrue(math.isclose(spectral.cineon(0),95/1023))
        self.assertTrue(math.isclose(spectral.cineon(1),685/1023))
        identity=bytes(v for b in range(33) for g in range(33) for r in range(33)
                       for v in (round(r*255/32),round(g*255/32),round(b*255/32)))
        for p in [(0,0,0),(1,1,1),(.4,.3,.2)]:
            self.assertTrue(all(abs(x-y*255)<1 for x,y in zip(spectral.sample(identity,p),p)))
        out=spectral.bake(identity)
        self.assertEqual(len(out),13**3*3)
        self.assertTrue(all(abs(v-95*255/1023)<=1 for v in out[:3]))
        self.assertTrue(all(abs(v-685*255/1023)<=1 for v in out[-3:]))

    def test_spectral_rejects_corrupt_data(self):
        with tempfile.TemporaryDirectory() as t:
            p=Path(t)
            (p/"a.tab").write_bytes(bytes(33**3*3))
            (p/"manifest").write_text("0"*64+"  a.tab\n")
            with self.assertRaisesRegex(ValueError,"checksum"):
                spectral.read_verified(p,p/"manifest")

if __name__=="__main__":
    unittest.main()
