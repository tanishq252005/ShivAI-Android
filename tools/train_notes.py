"""Train ShivAi's compact bilingual extractive-note classifier.
All examples below are synthetic, not user conversation data.
Run with scikit-learn; the APK only needs the exported linear weights.
"""
import pathlib, re, math
from sklearn.feature_extraction import DictVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import classification_report

examples={
"action": [
"please send the report by friday","i will call the client tomorrow","we should complete the project this week",
"remind me to submit the application","you need to finish the design","we must book the meeting room",
"can you review the document before lunch","let us discuss the roadmap with the mentor","prepare the presentation for monday",
"i need to pay the invoice","please schedule a follow up call","we have to update the database",
"send me the final version","please check the audio sample","assign this task to the developer","follow up with the customer",
"we should create the apk and test it","i will share the link with everyone","we need to collect feedback","please fix the bug today",
"we should buy the supplies","call the vendor and confirm the delivery","the team must complete the testing","check the deadline and submit the form",
"मुझे कल रिपोर्ट भेजनी है","शुक्रवार तक प्रोजेक्ट पूरा करना है","कृपया दस्तावेज भेज देना","आज शाम मीटिंग तय कर लो",
"हमें मेंटर से बात करनी है","कल ग्राहक को फोन करना है","इस हफ्ते डिजाइन पूरा करना है","सोमवार तक आवेदन जमा करना है",
"आप फाइल चेक कर लेना","हमें टेस्टिंग करनी है","रिपोर्ट तैयार करके भेज देना","पेमेंट करना बाकी है","कृपया समय की पुष्टि कर देना",
"कल तक काम पूरा कर देना","बग ठीक करना है","अगली बैठक के लिए प्रेजेंटेशन तैयार करो",
"kal report bhej dena","friday tak project complete karna hai","mujhe client ko call karna hai","mentor se baat karni hai",
"please file check kar lena","aaj testing karni hai","kal tak presentation ready karna hai","payment karna baaki hai"
],
"decision": [
"we decided to launch the product in january","we agreed to use the local database","the final decision is to use android",
"we have approved the design","everyone agreed to meet on tuesday","the team selected the smaller model",
"we will proceed with the original plan","we decided not to use cloud services","the budget has been approved",
"the client confirmed the deadline","we chose the blue and silver theme","we are going with option two",
"we agreed to postpone the launch","we decided that the app will work offline","we finalized the requirements","we approved the quotation",
"हमने ऑफलाइन मॉडल चुन लिया है","हमने फैसला किया कि ऐप एंड्रॉयड पर बनेगा","सभी ने डिजाइन मंजूर किया",
"हम सहमत हैं कि बैठक मंगलवार को होगी","बजट पास हो गया है","अंतिम निर्णय स्थानीय डेटाबेस का है",
"हमने लॉन्च अगले महीने करने का फैसला किया","ग्राहक ने तारीख की पुष्टि कर दी","हमने दूसरा विकल्प चुना","योजना तय हो गई है",
"humne offline model decide kiya","design approve ho gaya hai","humne blue theme select ki","sab meeting ke liye agree hain",
"client ne date confirm kar di","final decision android app hai","budget approve ho gaya"
],
"important": [
"the meeting starts at ten am","the project deadline is friday","the invoice amount is five thousand rupees",
"the budget is two lakh rupees","the password reset feature is incomplete","the server is down",
"the app supports hindi and english","the dataset contains two thousand records","the test failed on the older phone",
"we received the customer feedback yesterday","there is a problem with the microphone","the client wants the product next month",
"the event is on october twenty second","the battery lasts six hours","sales increased this quarter",
"the delivery is expected on monday","the user reported a login issue","the launch has been delayed",
"the price is three hundred rupees","the meeting location is the main office","the new version has a bug","the deadline is tomorrow",
"मीटिंग सुबह दस बजे शुरू होगी","रिपोर्ट की अंतिम तारीख शुक्रवार है","बजट पांच हजार रुपये है","सर्वर काम नहीं कर रहा है",
"ऐप में माइक्रोफोन की समस्या है","प्रोजेक्ट की लागत दो लाख है","ग्राहक को अगले महीने उत्पाद चाहिए",
"टेस्टिंग में समस्या मिली है","कार्यक्रम बाईस अक्टूबर को है","फाइल में दो हजार रिकॉर्ड हैं","डिलीवरी सोमवार को होगी",
"बैठक का स्थान मुख्य कार्यालय है","नई वर्जन में बग है","पेमेंट अभी नहीं हुआ है","रिपोर्ट अभी पूरी नहीं हुई है",
"meeting das baje hai","project deadline friday hai","budget paanch hazaar rupaye hai","app mein microphone issue hai",
"server down hai","client ko next month product chahiye","delivery monday ko hai","naya version crash ho raha hai","payment abhi nahi hua"
],
"chatter": [
"hello how are you","hi good morning","nice to meet you","okay okay yes","thank you very much","you know what i mean",
"um uh like basically","yeah right absolutely","what is going on","that is interesting","how was your day",
"i am just talking","my name is rahul","hello my name is priya","i am called ankit","see you later",
"good night everyone","uh okay fine","so anyway as i was saying","i am not sure you know","hmm okay",
"nice weather today","have a nice day","it was fun talking","tell me how are you",
"नमस्ते कैसे हो","हाँ ठीक है","बहुत बढ़िया धन्यवाद","मेरा नाम राहुल है","मेरा नाम प्रिया है",
"अच्छा अच्छा ठीक है","आप कैसे हैं","फिर मिलते हैं","शुभ प्रभात","ठीक है कोई बात नहीं","हाँ हाँ बिल्कुल",
"बहुत अच्छा लगा","क्या हाल है","अच्छा ठीक है धन्यवाद","हम्म हाँ","चलो ठीक है",
"hello bhai kaise ho","mera naam rahul hai","haan haan theek hai","acha okay","bas aise hi","nice to meet you yaar",
"chalo bye","thank you bhai","matlab you know","hmm theek hai"
]}
def features(text):
    words=re.findall(r"[A-Za-z0-9\u0900-\u097F]+",text.lower())
    words=[w for w in words if w]
    f={w:1 for w in words}
    f.update({a+" "+b:1 for a,b in zip(words,words[1:])})
    return f
texts=[]; labels=[]
for label,rows in examples.items():
    for row in rows:texts.append(row);labels.append(label)
v=DictVectorizer();X=v.fit_transform(map(features,texts))
m=LogisticRegression(C=4,max_iter=500,random_state=17,class_weight="balanced")
m.fit(X,labels)
heldout=[
("action","please send the updated slides tomorrow"),
("action","we need to finish the app by monday"),
("action","कृपया कल तक प्रेजेंटेशन भेज देना"),
("action","mujhe file submit karna hai"),
("decision","we decided to use a different theme"),
("decision","हमने नया डिजाइन चुन लिया है"),
("decision","aaj final design approve ho gaya"),
("important","the client reported a microphone issue"),
("important","मीटिंग शुक्रवार को दस बजे होगी"),
("important","budget teen hazaar rupaye hai"),
("chatter","good morning everyone"),
("chatter","नमस्ते मेरा नाम अमित है"),
("chatter","haan okay bhai"),
("chatter","um yeah thanks"),
]
pred=m.predict(v.transform(features(t) for l,t in heldout))
print("Synthetic held-out examples (not real-world benchmark):")
print(classification_report([l for l,t in heldout],pred,zero_division=0))
path=pathlib.Path(__file__).resolve().parents[1]/"app/src/main/assets/notes-model.tsv"
with path.open("w",encoding="utf-8") as f:
    f.write("shivai-notes-v1\t"+"\t".join(m.classes_)+"\n")
    f.write("bias\t"+"\t".join(f"{x:.8f}" for x in m.intercept_)+"\n")
    for i,word in enumerate(v.feature_names_):
        f.write(word+"\t"+"\t".join(f"{x:.8f}" for x in m.coef_[:,i])+"\n")
print("Exported",path.stat().st_size,"bytes;",len(texts),"synthetic training examples")
