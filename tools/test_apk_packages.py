"""Test packaging rules with small synthetic ZIPs (not actual APK builds)."""
import pathlib
import struct
import tempfile
import unittest
import zipfile
from check_apk_packages import ABIS,REQUIRED,check_packages

def elf(align):
    data=bytearray(120);data[:6]=b"\x7fELF\x02\x01"
    struct.pack_into("<Q",data,32,64);struct.pack_into("<HH",data,54,56,1)
    struct.pack_into("<I",data,64,1);struct.pack_into("<Q",data,112,align)
    return bytes(data)

class PackagingGateTest(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory()
        self.root=pathlib.Path(self.tmp.name)
        self.assets=self.root/"app/src/main/assets/models";self.assets.mkdir(parents=True)
        for name in REQUIRED:(self.assets/name).write_bytes(name.encode())
        self.out=self.root/"app/build/outputs/apk/debug";self.out.mkdir(parents=True)
        self.test=self.root/"app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
        self.test.parent.mkdir(parents=True)
        with zipfile.ZipFile(self.test,"w") as z:z.writestr("assets/hi-in.zip",b"hi-in.zip")
    def tearDown(self):self.tmp.cleanup()
    def make(self,compact=False,tamper=None,extra=None,wrong_abi=False,align=16384):
        for abi in ABIS:
            with zipfile.ZipFile(self.out/f"app-{abi}-debug.apk","w") as z:
                for name in REQUIRED:
                    if compact and name=="hi-in.zip":continue
                    z.writestr("assets/models/"+name,b"changed" if name==tamper else name.encode())
                if extra:z.writestr("assets/models/"+extra,b"unexpected")
                for lib in ("libsherpa-onnx-jni.so","libvosk.so"):z.writestr(f"lib/{abi}/{lib}",elf(align))
                if wrong_abi:z.writestr("lib/mips/other.so",b"placeholder")
    def test_full(self):
        self.make();report,_=check_packages(self.root);self.assertEqual(report["variant"],"full")
    def test_old_page_size(self):
        self.make(align=4096)
        with self.assertRaisesRegex(ValueError,"16384 required"):check_packages(self.root)
    def test_compact(self):
        self.make(True);report,_=check_packages(self.root,True);self.assertEqual(report["variant"],"compact")
        with self.assertRaises(ValueError):check_packages(self.root,False)
    def test_wrong_model(self):
        self.make(tamper="en-in.zip")
        with self.assertRaises(ValueError):check_packages(self.root)
    def test_extra_model(self):
        self.make(True,extra="ggml-small-q5_1.bin")
        with self.assertRaises(ValueError):check_packages(self.root,True)
    def test_wrong_abi(self):
        self.make(wrong_abi=True)
        with self.assertRaises(ValueError):check_packages(self.root)
    def test_compact_requires_hindi_import_fixture(self):
        self.make(True)
        with zipfile.ZipFile(self.test,"w") as z:z.writestr("assets/hi-in.zip",b"incorrect")
        with self.assertRaises(ValueError):check_packages(self.root,True)
if __name__=="__main__":unittest.main()
