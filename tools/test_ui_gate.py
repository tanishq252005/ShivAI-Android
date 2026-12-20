import unittest
import xml.etree.ElementTree as ET
from ui_gate import classify

class GateTest(unittest.TestCase):
    def classify(self, body):
        return classify(ET.fromstring("<hierarchy>"+body+"</hierarchy>"))
    def test_system_ui_only(self):
        body='<node package="android" resource-id="android:id/alertTitle" text="System UI isn\'t responding"/><node package="android" resource-id="android:id/aerr_wait" text="Wait" clickable="true" enabled="true" bounds="[18,334][301,382]"/>'
        self.assertEqual(self.classify(body),"SYSTEM_UI_WAIT 159 358")
        self.assertEqual(self.classify(body.replace("System UI", "ShivAi")), "APP_OR_OTHER_ANR")
    def test_valid(self):
        body='<node package="com.shivai.memory.preview" resource-id="com.shivai.memory.preview:id/recorder_start" text="Start recording" clickable="true" enabled="true" bounds="[20,200][300,248]"/>'
        self.assertEqual(self.classify(body),"RECORDER_READY")
        self.assertEqual(self.classify(body.replace("enabled=\"true\"","enabled=\"false\"")), "NOT_READY")
        self.assertEqual(self.classify(body.replace("[20,200][300,248]", "[20,200][20,200]")), "NOT_READY")
        self.assertEqual(self.classify(body.replace("com.shivai.memory.preview","android")), "NOT_READY")
    def test_nonmatching_nodes(self):
        self.assertEqual(self.classify('<node text="Start recording"/><node resource-id="com.shivai.memory.preview:id/recorder_start"/>'),"NOT_READY")

if __name__=="__main__":
    unittest.main()
